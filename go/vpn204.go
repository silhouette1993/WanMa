package smb

import (
	"context"
	"errors"
	"fmt"
	"net"
	"os/exec"
	"regexp"
	"strconv"
	"strings"
	"sync/atomic"
	"syscall"
	"time"
)

// Android treats the root script and its parent app as separate network users.
// Bind only the selected SMB socket. No routes or global VPN settings change.
var tunnel204 atomic.Pointer[route215]

type route215 struct {
	dest, dev        string
	uid, index, mark int
}

var noVPN204 = errors.New("selected VPN route unavailable")

func ip204(args ...string) string {
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
	defer cancel()
	data, err := exec.CommandContext(ctx, "/system/bin/ip", append([]string{"-4"}, args...)...).Output()
	if err != nil {
		return ""
	}
	return string(data)
}
func route204(host string, uid, mark int) string {
	a := []string{"route", "get", host}
	if mark != 0 {
		a = append(a, "mark", fmt.Sprintf("0x%x", mark))
	}
	text := ip204(append(a, "uid", strconv.Itoa(uid))...)
	m := regexp.MustCompile(" dev (tun[0-9]+) ").FindStringSubmatch(text)
	if len(m) != 2 {
		return ""
	}
	return m[1]
}
func planVPN217(host string, port, uid int) (*route215, error) {
	ip := net.ParseIP(host)
	if ip == nil || ip.To4() == nil || !ip.IsPrivate() || uid < 10000 || uid > 19999 {
		return nil, noVPN204
	}
	dev := route204(host, uid, 0)
	if dev == "" {
		return nil, noVPN204
	}
	it, err := net.InterfaceByName(dev)
	if err != nil {
		return nil, noVPN204
	}
	if !regexp.MustCompile("(?m)^" + regexp.QuoteMeta(host) + "(/32)? dev " + dev + " ").MatchString(ip204("route", "show", "table", dev)) {
		return nil, noVPN204
	}
	mark := 0
	if route204(host, 0, 0) != dev {
		patt := regexp.MustCompile("fwmark (0x[0-9a-f]+)/0x1ffff .*uidrange 0-0 lookup " + dev + "$")
		for _, line := range strings.Split(ip204("rule"), "\n") {
			m := patt.FindStringSubmatch(strings.TrimSpace(line))
			if len(m) != 2 {
				continue
			}
			x, e := strconv.ParseInt(m[1], 0, 32)
			if e == nil && x >= 0x10001 && x <= 0x1ffff {
				mark = int(x)
			}
		}
		if mark == 0 || route204(host, 0, mark) != dev {
			return nil, noVPN204
		}
	}
	next := &route215{net.JoinHostPort(host, strconv.Itoa(port)), dev, uid, it.Index, mark}
	return next, nil
}

type routeKey217 struct{}
type Route217 struct {
	dest      string
	old, next *route215
	commit    func() bool
}

func Prepare217(ctx context.Context, host string, port, uid int, vpn bool, commit func() bool) (context.Context, error) {
	p := &Route217{old: tunnel204.Load(), dest: net.JoinHostPort(host, strconv.Itoa(port)), commit: commit}
	if vpn {
		var e error
		p.next, e = planVPN217(host, port, uid)
		if e != nil {
			return nil, e
		}
	} else {
		// A LAN switch must actually use Wi-Fi/Ethernet, not a default VPN.
		for _, who := range []int{0, uid} {
			if !regexp.MustCompile(" dev (wlan|eth)[0-9]+ ").MatchString(ip204("route", "get", host, "uid", strconv.Itoa(who))) {
				return nil, noVPN204
			}
		}
	}
	return context.WithValue(ctx, routeKey217{}, p), nil
}
func UseSelectedTunnel204(host string, port, uid int) error {
	next, e := planVPN217(host, port, uid)
	if e != nil {
		return e
	}
	old := tunnel204.Load()
	if old != nil && (old.dest != next.dest || old.uid != uid) {
		return noVPN204
	}
	if !tunnel204.CompareAndSwap(old, next) {
		return noVPN204
	}
	return nil
}

// The control socket allows renewal only for the originally pinned destination.
func RenewSelectedTunnel215() error {
	v := tunnel204.Load()
	if v == nil {
		return noVPN204
	}
	host, port, err := net.SplitHostPort(v.dest)
	if err != nil || port != "445" {
		return noVPN204
	}
	return UseSelectedTunnel204(host, 445, v.uid)
}
func (v *route215) bindSelected204(network, addr string, raw syscall.RawConn) error {
	if v == nil {
		return noVPN204
	}
	if addr != v.dest || network != "tcp4" {
		return noVPN204
	}
	it, e := net.InterfaceByName(v.dev)
	if e != nil || it.Index != v.index {
		return noVPN204
	}
	host, _, e := net.SplitHostPort(addr)
	if e != nil || route204(host, v.uid, 0) != v.dev || route204(host, 0, v.mark) != v.dev {
		return noVPN204
	}
	var fail error
	e = raw.Control(func(fd uintptr) {
		fail = syscall.SetsockoptString(int(fd), syscall.SOL_SOCKET, syscall.SO_BINDTODEVICE, v.dev)
		if fail == nil && v.mark != 0 {
			fail = syscall.SetsockoptInt(int(fd), syscall.SOL_SOCKET, syscall.SO_MARK, v.mark)
		}
	})
	if e != nil {
		return e
	}
	return fail
}
