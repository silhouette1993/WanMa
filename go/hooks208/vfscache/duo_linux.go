//go:build duo_evict && linux

package vfscache

import (
	"os"
	"syscall"
)

func duoIdentity(fi os.FileInfo) ([7]int64, bool) {
	s, ok := fi.Sys().(*syscall.Stat_t)
	if !ok || s.Uid != 0 || s.Mode&07022 != 0 || (!fi.IsDir() && s.Nlink != 1) {
		return [7]int64{}, false
	}
	return [7]int64{int64(s.Dev), int64(s.Ino), s.Size, int64(s.Mtim.Sec), int64(s.Ctim.Sec), int64(s.Mtim.Nsec), int64(s.Ctim.Nsec)}, true
}
