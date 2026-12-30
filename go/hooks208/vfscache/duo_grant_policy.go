//go:build duo_evict

package vfscache

// Returns (desired mode, acceptable). No condition ever enables group write or other bits.
func grantMode31(uid, gid, mode uint32, links uint64, dir bool) (uint32, bool) {
	if uid != 0 || gid != 0 && gid != grantGID31 || !dir && links != 1 {
		return 0, false
	}
	old, want := uint32(0600), uint32(0640)
	if dir {
		old, want = 0700, 0750
	}
	return want, mode == old || mode == want || mode == want|(want>>3&7)
}
func passthrough31(gid, mode uint32) bool {
	return gid == 0 && mode == 0755 || gid == grantGID31 && mode == 0750
}
