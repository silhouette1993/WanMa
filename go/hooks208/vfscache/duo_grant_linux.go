//go:build duo_evict && linux

package vfscache

import (
	"bytes"
	"encoding/json"
	"github.com/rclone/rclone/vfs/vfscommon"
	"golang.org/x/sys/unix"
	"os"
	"path/filepath"
	"reflect"
	"strings"
	"time"
)

// A held read-only descriptor never follows a symlink. The directory and leaf
// identities are checked again on both sides of each descriptor operation.
type grantFD31 struct {
	fd   int
	rel  string
	st   unix.Stat_t
	want uint32
}

func (f *grantFD31) valid(base int) bool {
	var observed, actual unix.Stat_t
	if unix.Fstat(f.fd, &observed) != nil || !same31(&observed, &f.st) {
		return false
	}
	fd, e := open31(base, f.rel, f.want == 0750)
	if e != nil {
		return false
	}
	defer unix.Close(fd)
	return unix.Fstat(fd, &actual) == nil && same31(&observed, &actual)
}
func same31(a, b *unix.Stat_t) bool {
	return a.Dev == b.Dev && a.Ino == b.Ino && a.Size == b.Size && a.Nlink == b.Nlink &&
		a.Mtim == b.Mtim && a.Ctim == b.Ctim && a.Mode == b.Mode && a.Uid == b.Uid && a.Gid == b.Gid
}
func open31(base int, rel string, dir bool) (int, error) {
	flags := unix.O_RDONLY | unix.O_CLOEXEC | unix.O_NOFOLLOW | unix.O_NONBLOCK
	if dir {
		flags |= unix.O_DIRECTORY
	}
	resolve := unix.RESOLVE_NO_SYMLINKS | unix.RESOLVE_NO_MAGICLINKS
	if base != unix.AT_FDCWD {
		resolve |= unix.RESOLVE_BENEATH | unix.RESOLVE_NO_XDEV
	}
	return unix.Openat2(base, rel, &unix.OpenHow{Flags: uint64(flags), Resolve: uint64(resolve)})
}
func base31() (int, error) {
	fd, e := open31(unix.AT_FDCWD, duoBase, true)
	if e != nil {
		return -1, e
	}
	var st unix.Stat_t
	if unix.Fstat(fd, &st) != nil || st.Uid != 0 || st.Gid != grantGID31 || st.Mode&07777 != 0750 {
		unix.Close(fd)
		return -1, unix.EPERM
	}
	return fd, nil
}
func (f *grantFD31) apply(base int) bool {
	if !f.valid(base) {
		return false
	}
	if f.want == 0 {
		return true
	}
	if f.st.Gid != grantGID31 {
		if unix.Fchown(f.fd, -1, int(grantGID31)) != nil {
			return false
		}
		f.st.Gid = grantGID31
		if !f.after(base) {
			return false
		}
	}
	if f.st.Mode&07777 != f.want {
		if unix.Fchmod(f.fd, f.want) != nil {
			return false
		}
		f.st.Mode = (f.st.Mode &^ 07777) | f.want
		if !f.after(base) {
			return false
		}
	}
	return true
}
func (f *grantFD31) after(base int) bool {
	var cur unix.Stat_t
	if unix.Fstat(f.fd, &cur) != nil {
		return false
	}
	f.st.Ctim = cur.Ctim
	return f.valid(base)
}

func grantPair31(base int, name string, item *Item) int {
	var held []*grantFD31
	defer func() {
		for _, f := range held {
			unix.Close(f.fd)
		}
	}()
	var data, meta *grantFD31
	changed := false
	for _, branch := range []string{"vfs", "vfsMeta"} {
		rel := ""
		parts := strings.Split(branch+"/"+duoInstance+"/"+duoPrefix+name, "/")
		for i, part := range parts {
			rel = filepath.Join(rel, part)
			dir := i < len(parts)-1
			fd, e := open31(base, rel, dir)
			if e != nil {
				return -1
			}
			f := &grantFD31{fd: fd, rel: rel}
			held = append(held, f)
			st := &f.st
			if unix.Fstat(fd, st) != nil || st.Uid != 0 || dir && st.Mode&unix.S_IFMT != unix.S_IFDIR ||
				!dir && st.Mode&unix.S_IFMT != unix.S_IFREG {
				return -1
			}
			want, ok := grantMode31(st.Uid, st.Gid, st.Mode&07777, uint64(st.Nlink), dir)
			if !ok {
				return -1
			}
			f.want = want
			if st.Gid != grantGID31 || st.Mode&07777 != want {
				if _, e := unix.Fgetxattr(fd, "system.posix_acl_access", nil); e != unix.ENODATA && e != unix.ENOTSUP {
					return -1
				}
				changed = true
			}
			if !dir {
				if branch == "vfs" {
					data = f
				} else {
					meta = f
				}
			}
		}
	}
	if !changed {
		return 0
	}
	if data == nil || meta == nil || data.st.Ino == meta.st.Ino || data.st.Size != item.info.Size || data.st.Size <= 0 ||
		meta.st.Size <= 0 || meta.st.Size > 1024*1024 {
		return -1
	}
	raw := make([]byte, meta.st.Size)
	n, e := unix.Pread(meta.fd, raw, 0)
	var snap Info
	if e != nil || int64(n) != meta.st.Size || json.Unmarshal(raw, &snap) != nil || snap.Dirty || snap.Size != data.st.Size ||
		snap.Fingerprint == "" || snap.Fingerprint != item.info.Fingerprint || !reflect.DeepEqual(snap.Rs, item.info.Rs) {
		return -1
	}
	canonical, e := json.Marshal(&snap)
	var compact bytes.Buffer
	if e != nil || json.Compact(&compact, raw) != nil || !bytes.Equal(canonical, compact.Bytes()) {
		return -1
	}
	end := int64(0)
	for _, r := range snap.Rs {
		if r.Pos < end || r.Size <= 0 || r.Pos > snap.Size-r.Size {
			return -1
		}
		end = r.Pos + r.Size
	}
	if end == 0 {
		return -1
	}
	for _, f := range held {
		if !f.valid(base) {
			return -1
		}
	}
	for _, f := range held {
		if !f.apply(base) {
			return -3
		}
	}
	for _, f := range held {
		if !f.valid(base) {
			return -3
		}
	}
	return 1
}

func (c *Cache) DuoGrant(uid int) int {
	if uid != int(grantGID31) || os.Geteuid() != 0 || os.Getenv("DUO_EVICT") != "1" || c.fremote == nil || c.fremote.Name() != duoInstance ||
		c.fremote.Root()+"/" != duoPrefix || c.opt == nil || c.opt.CacheMode != vfscommon.CacheModeFull ||
		c.root != filepath.Join(duoBase, "vfs", duoInstance, duoPrefix) || c.metaRoot != filepath.Join(duoBase, "vfsMeta", duoInstance, duoPrefix) {
		return -1
	}
	base, e := base31()
	if e != nil {
		return -1
	}
	defer unix.Close(base)
	if !c.mu.TryLock() {
		return -2
	}
	names := make([]string, 0)
	for name := range c.item {
		if duoPath(name) {
			names = append(names, name)
		}
	}
	c.mu.Unlock()
	count := 0
	limit := time.Now().Add(4 * time.Second)
	for _, name := range names {
		if time.Now().After(limit) {
			return -2
		}
		rc := c.grantIdle31(base, name)
		if rc == -3 {
			return -3
		}
		if rc > 0 {
			count++
		}
	}
	return count
}
func (c *Cache) grantIdle31(base int, name string) int {
	if !duoGate.TryLock() {
		return -2
	}
	defer duoGate.Unlock()
	if !c.mu.TryLock() {
		return -2
	}
	defer c.mu.Unlock()
	item := c.item[name]
	if item == nil || !item.mu.TryLock() {
		return -2
	}
	defer item.mu.Unlock()
	if item.c != c || item.name != name || c.errItems[name] != nil || item.opens != 0 || item.info.Dirty || item.modified ||
		item.graceTimer != nil || item.closing != nil || item.beingReset || item.pendingAccesses != 0 || item.fd != nil ||
		item.downloaders != nil || c.outOfSpace || c.writeback == nil {
		return -2
	}
	if active, queued := c.writeback.Stats(); active != 0 || queued != 0 {
		return -2
	}
	return grantPair31(base, name, item)
}
