//go:build duo_evict

package vfs

import (
	"errors"
	"github.com/rclone/rclone/fs/rc"
	"github.com/rclone/rclone/vfs/vfscache"
	"os"
	"strconv"
)

func duoPin(c *vfscache.Cache, name string) func() { return c.DuoPin(name) }

// DuoEvict is a process-local hook only. The caller must authenticate the peer,
// verify a fresh one-time user approval and exclude companion reads and exports.
func DuoEvict(in rc.Params) (rc.Params, error) {
	fail := func(s string) (rc.Params, error) { return rc.Params{"result": s, "bytes": "0"}, errors.New(s) }
	if os.Getenv("DUO_EVICT") != "1" || len(in) != 10 {
		return fail("denied")
	}
	instance, ok := in["instance"].(string)
	name, okName := in["path"].(string)
	if !ok || !okName || instance != "yd" {
		return fail("denied")
	}
	var id [7]int64
	for j, k := range []string{"dev", "ino", "size", "mtime", "ctime", "mtimeNs", "ctimeNs"} {
		raw, ok := in[k].(string)
		n, e := strconv.ParseInt(raw, 10, 64)
		if !ok || e != nil || n < 0 || strconv.FormatInt(n, 10) != raw || (j >= 5 && n >= 1e9) || (j < 3 && n == 0) {
			return fail("denied")
		}
		id[j] = n
	}
	v, n := activeCacheEntries()
	if n != 1 || v == nil || v.ctx.Err() != nil || v.cache == nil {
		return fail("denied")
	}
	mid, ok := in["metadata"].([7]int64)
	if !ok {
		return fail("denied")
	}
	result, size := v.cache.DuoEvict(instance, name, id, mid)
	if result != "removed" {
		return fail(result)
	}
	return rc.Params{"result": result, "bytes": strconv.FormatInt(size, 10)}, nil
}
