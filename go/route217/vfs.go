//go:build duo_evict

package vfs

import (
	"context"
	"errors"
	"os"
)

type smb217 interface {
	DuoEndpoint() (string, string)
	DuoSwitch(context.Context, string, string, string, string, string) error
}

func Route217(ctx context.Context, root, from, port, to, next, share string) error {
	v, n := activeCacheEntries()
	raw, err := os.ReadFile("/proc/self/mountinfo")
	if err != nil || !grantMount31(string(raw)) || n != 1 || v == nil || v.cache == nil || v.f == nil || v.f.Root() != root || v.ctx.Err() != nil {
		return errors.New("unknown mount")
	}
	f, ok := v.f.(smb217)
	if !ok {
		return errors.New("unknown backend")
	}
	release, e := v.cache.DuoSwitchExclusive()
	if e != nil {
		return e
	}
	defer release()
	return f.DuoSwitch(ctx, from, port, to, next, share)
}
