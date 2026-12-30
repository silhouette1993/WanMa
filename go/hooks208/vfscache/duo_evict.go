//go:build duo_evict

package vfscache

import (
	"bytes"
	"encoding/json"
	"github.com/rclone/rclone/vfs/vfscommon"
	"io"
	"os"
	"path"
	"path/filepath"
	"reflect"
	"regexp"
	"strings"
	"sync"
	"unicode"
	"unicode/utf8"
)

const duoInstance = "yd"

var duoPrefix string
var duoBase string
var grantGID31 uint32

func Configure208(base, folder string, uid uint32) {
	duoBase = base
	duoPrefix = folder + "/"
	grantGID31 = uid
}

// Pin as soon as the handle acquires its path, before its lazy Item.Open.
// A global gate also excludes a pending rename into a different game path.
// TryLock is used on the eviction side; never wait for a file to be closed.
var duoGate sync.RWMutex

func (c *Cache) DuoPin(name string) func() {
	duoGate.RLock()
	return duoGate.RUnlock
}

var duoSave = regexp.MustCompile("(?i)(?:^|[\\s._()\\[\\]-])(?:sav\\d*|saves?\\w*|sram|ram|srm|dsv|dss|rtc|ss\\d*|st\\d*|slot\\d*|state\\w*|auto|bak\\d*|backups?|bkp|tmp|part|partial|trash|exports?|bios|sgm|mcr|memcard|battery|snapshots?|quick\\w*)(?:$|[\\s._()\\[\\]-])|存档|備份|备份|导出|回收站|存檔")

func duoPath(name string) bool {
	if duoPrefix == "" || strings.HasPrefix(name, "/") || len(name) > 3800 || !utf8.ValidString(name) || filepath.ToSlash(toOSPath(name)) != name {
		return false
	}
	parts := strings.Split(name, "/")
	if len(parts) < 2 || len(parts) > 64 {
		return false
	}
	for _, p := range parts {
		if p == "" || len(p) > 255 || p[0] == '.' || strings.HasSuffix(p, ".") || strings.TrimSpace(p) != p || strings.ContainsAny(p, ":\\*?\"<>|") || duoSave.MatchString(p) {
			return false
		}
		for _, r := range p {
			if unicode.IsControl(r) || unicode.In(r, unicode.Cf, unicode.Zl, unicode.Zp) {
				return false
			}
		}
	}
	ext := strings.ToLower(path.Ext(name))
	switch strings.ToUpper(parts[0]) {
	case "GBA", "NDS":
		if ext == ".zip" {
			return true
		}
	case "PSP":
		if ext == ".iso" || ext == ".chd" {
			return true
		}
	case "PS1":
		if ext == ".chd" {
			return true
		}
	}
	switch ext {
	case ".gba", ".gbc", ".gb", ".nds", ".3ds", ".cci", ".nes", ".sfc", ".smc", ".n64", ".z64", ".v64", ".gen", ".gcm", ".rvz", ".xci", ".nsp", ".cso":
		return true
	}
	return false
}

type duoStat func(os.FileInfo) ([7]int64, bool)

func duoCheck(base, rel string, stat duoStat) ([7]int64, bool) {
	var no [7]int64
	p := base
	for _, part := range append([]string{""}, strings.Split(path.Dir(rel), "/")...) {
		p = filepath.Join(p, part)
		f, e := os.Lstat(p)
		if e != nil || !f.IsDir() {
			return no, false
		}
		if _, ok := stat(f); !ok {
			return no, false
		}
	}
	f, e := os.Lstat(filepath.Join(base, rel))
	if e != nil || !f.Mode().IsRegular() {
		return no, false
	}
	return stat(f)
}

// DuoEvict only operates on this process's existing full-cache instance.
func (c *Cache) DuoEvict(instance, name string, id [7]int64, mid [7]int64) (string, int64) {
	if os.Getenv("DUO_EVICT") != "1" || instance != duoInstance || c.fremote == nil || c.fremote.Name() != instance || c.fremote.Root()+"/" != duoPrefix || c.opt == nil || c.opt.CacheMode != vfscommon.CacheModeFull {
		return "denied", 0
	}
	return c.duoEvict(duoBase, instance, name, id, mid, duoIdentity, (*os.Root).Remove)
}

func (c *Cache) duoEvict(base, instance, name string, id [7]int64, mid [7]int64, stat duoStat, remove func(*os.Root, string) error) (string, int64) {
	if instance != duoInstance || !duoPath(name) || c.root != filepath.Join(base, "vfs", instance, duoPrefix) || c.metaRoot != filepath.Join(base, "vfsMeta", instance, duoPrefix) {
		return "denied", 0
	}
	if !duoGate.TryLock() {
		return "busy", 0
	}
	defer duoGate.Unlock()
	if !c.mu.TryLock() {
		return "busy", 0
	}
	defer c.mu.Unlock()
	item := c.item[name]
	if item == nil {
		return "stale", 0
	}
	if !item.mu.TryLock() {
		return "busy", 0
	}
	defer item.mu.Unlock()
	if item.name != name || item.c != c || item.info.Size != id[2] || id[2] <= 0 || c.errItems[name] != nil {
		return "stale", 0
	}
	if item.opens != 0 || item.info.Dirty || item.modified || item.graceTimer != nil || item.closing != nil || item.beingReset || item.pendingAccesses != 0 || item.fd != nil || item.downloaders != nil || c.outOfSpace {
		return "busy", 0
	}
	if c.writeback == nil {
		return "denied", 0
	}
	if uploading, queued := c.writeback.Stats(); uploading != 0 || queued != 0 {
		return "busy", 0
	}
	data := "vfs/" + instance + "/" + duoPrefix + name
	meta := "vfsMeta/" + instance + "/" + duoPrefix + name
	a, ok := duoCheck(base, data, stat)
	if !ok || a != id {
		return "stale", 0
	}
	b, ok := duoCheck(base, meta, stat)
	if !ok || b != mid || b[0] != a[0] || b[1] == a[1] || b[2] <= 0 || b[2] > 1024*1024 {
		return "denied", 0
	}
	root, e := os.OpenRoot(base)
	if e != nil {
		return "denied", 0
	}
	defer root.Close()
	mf, e := root.Open(meta)
	if e != nil {
		return "denied", 0
	}
	raw, e := io.ReadAll(io.LimitReader(mf, b[2]+1))
	mf.Close()
	var snap Info
	if e != nil || int64(len(raw)) != b[2] || json.Unmarshal(raw, &snap) != nil ||
		snap.Dirty || snap.Size != a[2] || snap.Fingerprint == "" || snap.Fingerprint != item.info.Fingerprint ||
		!reflect.DeepEqual(snap.Rs, item.info.Rs) {
		return "stale", 0
	}
	// Only accept this version's persisted Info schema. In particular, never
	// allow duplicate Dirty keys to override an earlier true value.
	var compact bytes.Buffer
	canonical, err := json.Marshal(&snap)
	if err != nil || json.Compact(&compact, raw) != nil || !bytes.Equal(compact.Bytes(), canonical) {
		return "stale", 0
	}
	end := int64(0)
	for _, r := range snap.Rs {
		if r.Pos < end || r.Size <= 0 || r.Pos > a[2]-r.Size {
			return "stale", 0
		}
		end = r.Pos + r.Size
	}
	size := snap.Rs.Size()
	if size <= 0 {
		return "stale", 0
	}
	// c.used is periodically sampled and can be stale. Rebuild it like updateUsed.
	var remaining int64
	for key, other := range c.item {
		if key == name {
			continue
		}
		if other == item || !other.mu.TryLock() {
			return "busy", 0
		}
		n := other.info.Rs.Size()
		other.mu.Unlock()
		if n < 0 || remaining+n < remaining {
			return "uncertain", 0
		}
		remaining += n
	}
	if fresh, ok := duoCheck(base, data, stat); !ok || fresh != a {
		return "stale", 0
	}
	if fresh, ok := duoCheck(base, meta, stat); !ok || fresh != b {
		return "stale", 0
	}
	if e = remove(root, data); e != nil {
		return "uncertain", 0
	}
	if _, e = root.Lstat(data); !os.IsNotExist(e) {
		return "uncertain", 0
	}
	// At this point the data is gone. Do not serve its old ranges, even if
	// metadata cleanup fails. Force manual review before another eviction.
	delete(c.item, name)
	c.used = remaining
	if fresh, ok := duoCheck(base, meta, stat); !ok || fresh != b {
		return "partial", 0
	}
	if e = remove(root, meta); e != nil {
		return "partial", 0
	}
	if _, e = root.Lstat(meta); !os.IsNotExist(e) {
		return "partial", 0
	}
	return "removed", size
}
