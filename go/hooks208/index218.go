//go:build duo_evict

package vfs

import (
	"context"
	"errors"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/dirtree"
	"github.com/rclone/rclone/fs/walk"
	"path"
	"strings"
	"time"
)

// Store metadata in the mount's own path lookup tables, never a second copy
// of the library. A new mount cannot reuse stale metadata from a different NAS.
func Index218(ctx context.Context, platform string) (dirs, files uint32, err error) {
	return Index220(ctx, platform, false, nil)
}

// Only known companion art under <platform>/media/<game>/ is optional.
// This changes the in-memory listing only, never the SMB store or file cache.
func optionalArt220(platform, name string) bool {
	parts := strings.Split(name, "/")
	if len(parts) != 4 || parts[0] != platform || !strings.EqualFold(parts[1], "media") || parts[2] == "" {
		return false
	}
	leaf := strings.ToLower(parts[3])
	ext := path.Ext(leaf)
	switch ext {
	case ".jpg", ".jpeg", ".png", ".webp":
	default:
		return false
	}
	switch strings.TrimSuffix(leaf, ext) {
	case "boxfront", "boxback", "screenshot", "background", "fanart", "clearlogo", "wheel", "title", "titlescreen", "banner", "logo", "snap", "cover", "preview":
		return true
	}
	return false
}
func Index220(ctx context.Context, platform string, lite bool, skipped *uint32) (dirs, files uint32, err error) {
	v, n := activeCacheEntries()
	bad := errors.New("index unavailable")
	if n != 1 || v == nil || v.cache == nil || v.ctx.Err() != nil || !v.Opt.ReadOnly || platform == "" || platform == "." || platform == ".." || strings.ContainsAny(platform, "/\\\x00") {
		return 0, 0, bad
	}
	root, e := v.Root()
	if e != nil {
		return 0, 0, e
	}
	node, e := root.Stat(platform)
	if e != nil {
		return 0, 0, e
	}
	d, ok := node.(*Dir)
	if !ok || d.Path() != platform {
		return 0, 0, bad
	}
	when := time.Now()
	scan, config := fs.AddConfig(v.ctx)
	if config.Checkers > 8 {
		config.Checkers = 8
	}
	if config.Checkers < 1 {
		return 0, 0, bad
	}
	tree := dirtree.DirTree{}
	var budget int
	// walk serialises its callbacks. Don't publish a partial tree on a failed list.
	e = walk.Walk(scan, d.f, platform, false, -1, func(dir string, entries fs.DirEntries, listErr error) error {
		if listErr != nil {
			return listErr
		}
		if ctx.Err() != nil {
			return ctx.Err()
		}
		if dir != platform && !strings.HasPrefix(dir, platform+"/") || len(dir) > 3800 || strings.Count(dir, "/") > 64 || dirs >= 20000 {
			return bad
		}
		dirs++
		for _, entry := range entries {
			name := entry.Remote()
			if path.Dir(name) != dir || path.Clean(name) != name || strings.ContainsAny(name, "\\\x00") {
				return bad
			}
			budget += len(name) + 256
			if budget > 48<<20 {
				return bad
			}
			if _, ok := entry.(fs.Object); ok {
				files++
			}
		}
		tree[dir] = entries
		return nil
	})
	if e != nil {
		return 0, 0, e
	}
	if ctx.Err() != nil || v.ctx.Err() != nil || len(tree) == 0 {
		return 0, 0, bad
	}
	for _, entries := range tree {
		for _, entry := range entries {
			if _, ok := entry.(fs.Directory); ok {
				if _, listed := tree[entry.Remote()]; !listed {
					return 0, 0, bad
				}
			}
		}
	}
	var held uint32
	if lite {
		hasPegasus := false
		for _, entry := range tree[platform] {
			if _, ok := entry.(fs.Object); ok && strings.EqualFold(path.Base(entry.Remote()), "metadata.pegasus.txt") {
				hasPegasus = true
				break
			}
		}
		if hasPegasus {
			for dir, entries := range tree {
				keep := entries[:0]
				for _, entry := range entries {
					if _, ok := entry.(fs.Object); ok && optionalArt220(platform, entry.Remote()) {
						held++
						continue
					}
					keep = append(keep, entry)
				}
				tree[dir] = keep
			}
		}
	}
	root.mu.RLock()
	defer root.mu.RUnlock()
	if root.items[platform] != d {
		return 0, 0, bad
	}
	d.mu.Lock()
	defer d.mu.Unlock()
	if ctx.Err() != nil || v.ctx.Err() != nil {
		return 0, 0, bad
	}
	if e = d._readDirFromDirTree(tree, when); e != nil {
		d.read = time.Time{}
		return 0, 0, e
	}
	d.read = when
	d.cleanupTimer.Reset(time.Duration(v.Opt.DirCacheTime * 2))
	if skipped != nil {
		*skipped = held
	}
	return dirs, files - held, nil
}
