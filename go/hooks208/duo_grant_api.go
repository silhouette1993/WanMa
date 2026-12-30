//go:build duo_evict && linux

package vfs

import (
	"os"
	"strings"
)

// DuoGrant is called only after SO_PEERCRED UID/GID and APK verification.
func DuoGrant(uid int) int {
	if uid < 10000 || uid > 19999 || os.Geteuid() != 0 || os.Getenv("DUO_EVICT") != "1" {
		return -1
	}
	v, n := activeCacheEntries()
	if n != 1 || v == nil || v.ctx.Err() != nil || v.cache == nil {
		return -1
	}
	raw, e := os.ReadFile("/proc/self/mountinfo")
	if e != nil || !grantMount31(string(raw)) {
		return -1
	}
	return v.cache.DuoGrant(uid)
}

func grantMount31(rows string) bool {
	found := false
	for _, row := range strings.Split(rows, "\n") {
		f := strings.Fields(row)
		if len(f) < 5 || f[4] != "/mnt/ydportable" {
			continue
		}
		if found || f[3] != "/" || len(f) < 10 {
			return false
		}
		i := 6
		for i < len(f) && f[i] != "-" {
			i++
		}
		if i+3 >= len(f) || f[i+1] != "fuse.rclone" || f[i+2] != "WanMa-"+os.Getenv("WM_PROFILE") {
			return false
		}
		found = true
	}
	return found
}
