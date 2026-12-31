//go:build duo_evict

package vfscache

import (
	"errors"
	"fmt"
	"sync"

	"github.com/rclone/rclone/vfs/vfscommon"
)

var (
	errDuoSwitchState = errors.New("duo switch: cache state not switchable")
	errDuoSwitchBusy  = errors.New("duo switch: cache busy")
)

// DuoSwitchExclusive acquires the process-wide VFS handle gate in write mode.
// Existing open handles hold duoGate.RLock via DuoPin, so TryLock fails
// immediately instead of waiting for a busy file to close. While held, new
// RWFileHandle creation (and therefore new reads/writes in full-cache mode)
// blocks at DuoPin.
//
// The returned release only unlocks duoGate. All c.mu/item.mu locks are
// released before returning, so the caller may hold the gate across the
// backend DuoSwitch call without holding a lock the backend could re-enter.
func (c *Cache) DuoSwitchExclusive() (func(), error) {
	if c == nil || c.ctx == nil || c.ctx.Err() != nil {
		return nil, fmt.Errorf("%w: cache unavailable", errDuoSwitchState)
	}
	if c.fremote == nil || duoPrefix == "" || c.fremote.Root()+"/" != duoPrefix || c.opt == nil ||
		c.opt.CacheMode != vfscommon.CacheModeFull || c.writeback == nil ||
		c.root == "" || c.metaRoot == "" {
		return nil, fmt.Errorf("%w: requires full cache on the mounted root", errDuoSwitchState)
	}
	if !duoGate.TryLock() {
		return nil, fmt.Errorf("%w: open handle or another maintenance operation", errDuoSwitchBusy)
	}
	var once sync.Once
	release := func() {
		once.Do(duoGate.Unlock)
	}
	if err := c.duoSwitchIdle(); err != nil {
		release()
		return nil, err
	}
	return release, nil
}

// duoSwitchIdle checks every cached item and the writeback queue while the
// exclusive gate is held. It uses only TryLock and never waits for a busy item.
// The caller must not hold c.mu or item.mu across the backend switch call.
func (c *Cache) duoSwitchIdle() error {
	if active, queued := c.writeback.Stats(); active != 0 || queued != 0 {
		return fmt.Errorf("%w: writeback active=%d queued=%d", errDuoSwitchBusy, active, queued)
	}
	if !c.mu.TryLock() {
		return fmt.Errorf("%w: cache lock held", errDuoSwitchBusy)
	}
	defer c.mu.Unlock()
	if c.outOfSpace {
		return fmt.Errorf("%w: cache out of space", errDuoSwitchBusy)
	}
	if len(c.errItems) != 0 {
		return fmt.Errorf("%w: unresolved cache errors=%d", errDuoSwitchBusy, len(c.errItems))
	}
	for name, item := range c.item {
		if item == nil {
			return fmt.Errorf("%w: nil cache item %q", errDuoSwitchBusy, name)
		}
		if !item.mu.TryLock() {
			return fmt.Errorf("%w: item lock held %q", errDuoSwitchBusy, name)
		}
		busy := item.c != c || item.name != name || item.opens != 0 ||
			item.info.Dirty || item.modified || item.graceTimer != nil ||
			item.closing != nil || item.beingReset || item.pendingAccesses != 0 ||
			item.fd != nil || item.downloaders != nil
		item.mu.Unlock()
		if busy {
			return fmt.Errorf("%w: item not idle %q", errDuoSwitchBusy, name)
		}
	}
	return nil
}
