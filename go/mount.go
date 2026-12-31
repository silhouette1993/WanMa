package main

import (
	"context"
	"crypto/sha256"
	"encoding/binary"
	"encoding/json"
	"errors"
	"fmt"
	_ "github.com/rclone/rclone/backend/local"
	"github.com/rclone/rclone/backend/smb"
	"github.com/rclone/rclone/cmd"
	_ "github.com/rclone/rclone/cmd/mount"
	_ "github.com/rclone/rclone/cmd/mount2"
	"github.com/rclone/rclone/fs/config"
	"github.com/rclone/rclone/fs/config/obscure"
	"github.com/rclone/rclone/fs/rc"
	"github.com/rclone/rclone/vfs"
	"github.com/rclone/rclone/vfs/vfscache"
	"io"
	"net"
	"os"
	"os/exec"
	"regexp"
	"strconv"
	"strings"
	"syscall"
	"time"
)

const point = "/mnt/ydportable"
const work = "/data/local/ydportable2"

var testVpnOnly = "no"

type Profile struct {
	VPN                                              bool
	Host, User, Domain, Password, Share, Folder, Key string
	Port                                             int
}

var ident = regexp.MustCompile("^[0-9a-f]{64}$")

func valid(p Profile) bool {
	if !ident.MatchString(p.Key) || p.Port < 1 || p.Port > 65535 || p.User == "" || p.Password == "" || !regexp.MustCompile("^[A-Za-z0-9][A-Za-z0-9.-]{0,252}$").MatchString(p.Host) {
		return false
	}
	if strings.Contains(p.Share, "/") || p.Folder == "" {
		return false
	}
	for _, s := range strings.Split(p.Share+"/"+p.Folder, "/") {
		if s == "" || s == "." || s == ".." || strings.TrimSpace(s) != s || strings.ContainsAny(s, "\\:\x00\r\n") {
			return false
		}
	}
	return true
}
func peer(c *net.UnixConn, uid uint32) bool {
	r, e := c.SyscallConn()
	if e != nil {
		return false
	}
	var ok bool
	e = r.Control(func(fd uintptr) {
		u, err := syscall.GetsockoptUcred(int(fd), syscall.SOL_SOCKET, syscall.SO_PEERCRED)
		ok = err == nil && u.Uid == uid && u.Gid == uid
	})
	return e == nil && ok
}
func listen(name string) (*net.UnixListener, error) {
	return net.ListenUnix("unix", &net.UnixAddr{Name: "@com.dsh.nascache.portable." + name, Net: "unix"})
}
func receive(uid uint32, key string) (Profile, error) {
	var p Profile
	l, e := listen("start200")
	if e != nil {
		return p, e
	}
	defer l.Close()
	ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
	defer cancel()
	_, contentErr := os.Stat("/system/bin/content")
	go func() {
		if contentErr != nil {
			_ = exec.CommandContext(ctx, "/system/bin/am", "broadcast", "--user", "0", "-a", "com.dsh.nascache.portable.MOUNT", "-n", "com.dsh.nascache.portable/com.dsh.nascache.MountProvider$Start212").Run()
			return
		}
		_ = exec.CommandContext(ctx, "/system/bin/content", "call", "--user", "0", "--uri", "content://com.dsh.nascache.portable.start", "--method", "mount", "--arg", key).Run()
	}()
	l.SetDeadline(time.Now().Add(19 * time.Second))
	for {
		c, err := l.AcceptUnix()
		if err != nil {
			return p, err
		}
		if !peer(c, uid) {
			c.Close()
			continue
		}
		defer c.Close()
		c.SetDeadline(time.Now().Add(5 * time.Second))
		if contentErr != nil {
			if _, e := io.WriteString(c, key); e != nil {
				return p, e
			}
		}
		if json.NewDecoder(io.LimitReader(c, 32768)).Decode(&p) != nil || !valid(p) || p.Key != key {
			return p, errors.New("profile")
		}
		return p, nil
	}
}
func refresh(path string, deep bool) bool {
	call := rc.Calls.Get("vfs/refresh")
	if call == nil {
		return false
	}
	args := rc.Params{"recursive": strconv.FormatBool(deep)}
	if path != "" {
		args["dir"] = path
	}
	out, err := call.Fn(context.Background(), args)
	if err != nil {
		return false
	}
	m, ok := out["result"].(map[string]string)
	return ok && m[path] == "OK"
}
func verifiedEmpty(path string) bool {
	if !refresh(path, false) {
		return false
	}
	es, err := os.ReadDir(point + "/" + path)
	return err == nil && len(es) == 0
}

// Cache maintenance is local to this exact mount, profile and peer UID.
func cache208(c *net.UnixConn, op byte, uid uint32, prefix string) int32 {
	if op == 8 {
		return int32(vfs.DuoGrant(int(uid)))
	}
	var size uint32
	if binary.Read(c, binary.BigEndian, &size) != nil || size < 1 || size > 3800 {
		return -1
	}
	path := make([]byte, size)
	if _, e := io.ReadFull(c, path); e != nil || !strings.HasPrefix(string(path), prefix) {
		return -1
	}
	var data, meta [7]int64
	if binary.Read(c, binary.BigEndian, &data) != nil || binary.Read(c, binary.BigEndian, &meta) != nil {
		return -1
	}
	params := rc.Params{"instance": "yd", "path": string(path)[len(prefix):], "metadata": meta}
	for i, k := range []string{"dev", "ino", "size", "mtime", "ctime", "mtimeNs", "ctimeNs"} {
		params[k] = strconv.FormatInt(data[i], 10)
	}
	res, e := vfs.DuoEvict(params)
	if e == nil && res["result"] == "removed" {
		return 1
	}
	switch res["result"] {
	case "busy":
		return -2
	case "denied", "stale":
		return -1
	}
	return -3
}

type address217 struct {
	host string
	port int
	vpn  bool
}

// Single-threaded serve() owns both the active route and all refreshes.
var active217 address217

func endpoint217(host string, port int) bool {
	ip := net.ParseIP(host)
	return ip != nil && ip.To4() != nil && ip.IsPrivate() && host == ip.String() && port > 0 && port <= 65535
}
func change217(c *net.UnixConn, uid uint32, prefix string, op byte) byte {
	var req struct {
		From, To   string
		Port, Next int
		VPN, Bind  bool
	}
	var n uint16
	if binary.Read(c, binary.BigEndian, &n) != nil || n == 0 || n > 640 {
		return 22
	}
	buf := make([]byte, n)
	if _, e := io.ReadFull(c, buf); e != nil || json.Unmarshal(buf, &req) != nil {
		return 22
	}
	if active217 != (address217{req.From, req.Port, req.VPN}) {
		return 21
	}
	if op == 12 {
		return 0
	}
	if !endpoint217(req.From, req.Port) || !endpoint217(req.To, req.Next) || req.From == req.To || req.Bind && req.Next != 445 {
		return 22
	}
	ctx, cancel := context.WithTimeout(context.Background(), 16*time.Second)
	defer cancel()
	plan, err := smb.Prepare217(ctx, req.To, req.Next, int(uid), req.Bind, func() bool {
		c.SetDeadline(time.Now().Add(6 * time.Second))
		if _, e := c.Write([]byte{1}); e != nil {
			return false
		}
		var ack [1]byte
		_, e := io.ReadFull(c, ack[:])
		return e == nil && ack[0] == 2
	})
	if err != nil {
		return 24
	}
	root := strings.TrimSuffix(prefix, "/")
	err = vfs.Route217(plan, root, req.From, strconv.Itoa(req.Port), req.To, strconv.Itoa(req.Next), strings.SplitN(root, "/", 2)[0])
	if err != nil {
		if strings.Contains(err.Error(), "busy") || strings.Contains(err.Error(), "in use") || strings.Contains(err.Error(), "in progress") {
			return 25
		}
		return 23
	}
	active217 = address217{req.To, req.Next, req.Bind}
	return 0
}
func batch217(c *net.UnixConn, op byte) {
	prime := op == 14
	var n uint16
	if binary.Read(c, binary.BigEndian, &n) != nil || n == 0 || n > 512 {
		return
	}
	hashes := make([][32]byte, n)
	if binary.Read(c, binary.BigEndian, hashes) != nil {
		return
	}
	c.SetDeadline(time.Time{})
	if !refresh("", false) {
		return
	}
	entries, e := os.ReadDir(point)
	if e != nil {
		return
	}
	index := map[[32]byte]string{}
	for _, d := range entries {
		if d.IsDir() {
			index[sha256.Sum256([]byte(d.Name()))] = d.Name()
		}
	}
	var count uint16
	var dirs, files, skipped uint32
	ctx, cancel := context.WithTimeout(context.Background(), 110*time.Second)
	defer cancel()
	for _, h := range hashes {
		if ctx.Err() != nil {
			break
		}
		name, ok := index[h]
		if !ok {
			continue
		}
		delete(index, h)
		if op == 15 || op == 16 {
			var held uint32
			d, f, e := vfs.Index220(ctx, name, op == 16, &held)
			if e == nil {
				skipped += held
				dirs += d
				files += f
				count++
			}
			continue
		}
		if refresh(name, !prime) || (!prime && verifiedEmpty(name)) {
			count++
		}
	}
	c.SetWriteDeadline(time.Now().Add(time.Second))
	_ = binary.Write(c, binary.BigEndian, count)
	if op == 15 || op == 16 {
		_ = binary.Write(c, binary.BigEndian, [2]uint32{dirs, files})
		if op == 16 {
			_ = binary.Write(c, binary.BigEndian, skipped)
		}
	}
}
func control(c *net.UnixConn, key string, uid uint32, prefix string) {
	defer c.Close()
	c.SetDeadline(time.Now().Add(3 * time.Second))
	b := make([]byte, 65)
	if _, err := io.ReadFull(c, b); err != nil || string(b[:64]) != key {
		return
	}
	if b[64] == 13 || b[64] == 14 || b[64] == 15 || b[64] == 16 {
		batch217(c, b[64])
		return
	}
	if b[64] == 11 || b[64] == 12 {
		c.SetDeadline(time.Now().Add(24 * time.Second))
		status := change217(c, uid, prefix, b[64])
		c.SetWriteDeadline(time.Now().Add(2 * time.Second))
		c.Write([]byte{status})
		return
	}
	if b[64] == 8 || b[64] == 9 {
		c.SetDeadline(time.Now().Add(12 * time.Second))
		rc := cache208(c, b[64], uid, prefix)
		_ = binary.Write(c, binary.BigEndian, rc)
		return
	}
	var hash [32]byte
	if b[64] == 7 {
		if _, err := io.ReadFull(c, hash[:]); err != nil {
			return
		}
	}
	c.SetDeadline(time.Time{})
	status := byte(23)
	if b[64] == 10 {
		// Authenticate as for all control operations. Never take a host or device from IPC.
		if smb.RenewSelectedTunnel215() == nil && refresh("", false) {
			status = 0
		}
	} else if b[64] == 0 || b[64] == 6 {
		if refresh("", b[64] == 0) {
			status = 0
		}
	} else if b[64] == 7 && refresh("", false) {
		es, err := os.ReadDir(point)
		if err == nil {
			status = 26
			for _, d := range es {
				if d.IsDir() && sha256.Sum256([]byte(d.Name())) == hash {
					status = 23
					if refresh(d.Name(), true) || verifiedEmpty(d.Name()) {
						status = 0
					}
					break
				}
			}
		}
	} else if b[64] == 1 {
		if _, err := os.ReadDir(point); err == nil {
			status = 0
		}
	}
	c.Write([]byte{status})
}
func serve(l *net.UnixListener, uid uint32, key string, prefix string) {
	for {
		c, e := l.AcceptUnix()
		if e != nil {
			return
		}
		if !peer(c, uid) {
			c.Close()
			continue
		}
		control(c, key, uid, prefix)
	}
}
func setup(p Profile) bool {
	if config.SetConfigPath(os.DevNull) != nil {
		return false
	}
	pass, e := obscure.Obscure(p.Password)
	if e != nil {
		return false
	}
	for k, v := range map[string]string{"type": "smb", "host": p.Host, "port": strconv.Itoa(p.Port), "user": p.User, "domain": p.Domain, "pass": pass} {
		config.FileSetValue("yd", k, v)
	}
	return true
}
func main() {
	if os.Getuid() != 0 || len(os.Args) != 3 || !ident.MatchString(os.Args[2]) {
		os.Exit(2)
	}
	u, err := strconv.ParseUint(os.Args[1], 10, 32)
	if err != nil || u < 10000 || u > 19999 {
		os.Exit(2)
	}
	// Linux abstract sockets disappear on exit (including SIGKILL). Reserve
	// before starting IPC. This endpoint never accepts or sends any data.
	owner, lockErr := listen("instance213")
	if lockErr != nil {
		if errors.Is(lockErr, syscall.EADDRINUSE) {
			os.Exit(13)
		}
		os.Exit(14)
	}
	defer owner.Close()
	uid := uint32(u)
	p, e := receive(uid, os.Args[2])
	os.Clearenv()
	os.Setenv("HOME", work)
	os.Setenv("TMPDIR", work)
	os.Setenv("PATH", "/system/bin:/vendor/bin")
	if e != nil || !setup(p) {
		os.Exit(3)
	}
	if (p.VPN || testVpnOnly == "yes") && smb.UseSelectedTunnel204(p.Host, p.Port, int(uid)) != nil {
		os.Exit(12)
	}
	l, err := listen("refresh200")
	if err != nil {
		os.Exit(4)
	}
	base := "/data/local/wanma-cache-" + p.Key
	if e := os.Mkdir(base, 0700); e == nil {
		if os.Chown(base, 0, int(uid)) != nil || os.Chmod(base, 0750) != nil {
			os.Exit(5)
		}
	} else if !os.IsExist(e) {
		os.Exit(5)
	}
	var st syscall.Stat_t
	if syscall.Lstat(base, &st) != nil || st.Uid != 0 || st.Gid != uid || st.Mode != syscall.S_IFDIR|0750 {
		os.Exit(5)
	}
	os.Setenv("DUO_EVICT", "1")
	os.Setenv("WM_PROFILE", p.Key)
	vfscache.Configure208(base, p.Share+"/"+p.Folder, uid)
	active217 = address217{p.Host, p.Port, p.VPN}
	go serve(l, uid, p.Key, p.Share+"/"+p.Folder+"/")
	os.Args = []string{"yd", "mount2", fmt.Sprintf("yd:%s/%s", p.Share, p.Folder), point, "--config", os.DevNull, "--read-only", "--allow-other", "--uid", "1023", "--gid", "1023", "--umask", "000", "--dir-perms", "0777", "--file-perms", "0666", "--cache-dir", base, "--devname", "WanMa-" + p.Key, "--vfs-cache-mode", "full", "--vfs-cache-max-size", "10G", "--vfs-cache-max-age", "72h", "--vfs-cache-poll-interval", "5m", "--max-read-ahead", "16k", "--buffer-size", "0", "--vfs-read-chunk-size", "128k", "--vfs-read-chunk-size-limit", "16M", "--dir-cache-time", "30m", "--poll-interval", "0", "--contimeout", "15s", "--timeout", "60s", "--retries", "1", "--low-level-retries", "2", "--exclude", "*.downloading", "--exclude", "*.part", "--exclude", "*.tmp", "--exclude", "*.aria2", "--exclude", "*.crdownload", "--exclude", "Thumbs.db", "--exclude", ".DS_Store"}
	cmd.Main()
}
