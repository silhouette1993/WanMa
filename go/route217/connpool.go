package smb

import (
	"context"
	"errors"
	"fmt"
	"net"
	"os"
	"sync"
	"sync/atomic"
	"time"

	"github.com/cloudsoda/go-smb2"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/accounting"
	"github.com/rclone/rclone/fs/config/obscure"
	"github.com/rclone/rclone/fs/fshttp"
	"golang.org/x/sync/errgroup"
)

// duoPoolState is the per-Fs switch barrier and current dial endpoint. The
// mutable fields are protected by Fs.poolMu so a successful switch, pool
// replacement and endpoint publication are one atomic step. The map entry is
// never replaced; it keeps the barrier stable for the lifetime of Fs.
type duoPoolState struct {
	borrowed35 atomic.Int32
	server35   [16]byte
	gate       sync.RWMutex
	gen        uint64
	host       string
	port       string
	init       bool
}

// DuoIdentityEvidence is server-issued metadata for the fixed Roms directory.
// It is deliberately metadata only: no file content is read. FileId is the
// SMB server's file reference (MFT/inode-style, not a client path); the
// timestamps are the server's create/write/change values for that same object.
// Host/Port record which endpoint returned it for the optional verifier.
type DuoIdentityEvidence struct {
	ServerID      [16]byte
	Host          string
	Port          string
	Share         string
	IsDir         bool
	FileID        uint64
	CreationTime  time.Time
	LastWriteTime time.Time
	ChangeTime    time.Time
}

var duoPoolStates sync.Map // map[*Fs]*duoPoolState

func duoStateFor(f *Fs) *duoPoolState {
	if v, ok := duoPoolStates.Load(f); ok {
		return v.(*duoPoolState)
	}
	st := &duoPoolState{}
	v, _ := duoPoolStates.LoadOrStore(f, st)
	return v.(*duoPoolState)
}

// duoActiveLocked returns the endpoint used by the next new connection. The
// caller holds f.poolMu. Initial state is exactly the original config.
func duoActiveLocked(f *Fs, st *duoPoolState) (host, port string, gen uint64) {
	if !st.init {
		st.host = f.opt.Host
		st.port = f.opt.Port
		st.init = true
	}
	return st.host, st.port, st.gen
}

// Test seams. Production never sets these; package tests replace them to avoid
// real network/dial while exercising the same lock and commit paths.
var (
	duoNewConnectionHook func(f *Fs, ctx context.Context, share, host, port string, gen uint64) (*conn, error)
	duoProbeTargetHook   func(ctx context.Context, f *Fs, host, port, share string) (DuoIdentityEvidence, error)
)

// dial starts a client connection to the given SMB server. It is kept for
// upstream tests and callers that use the original signature.
func (f *Fs) dial(ctx context.Context, network, addr string) (c *conn, err error) {
	return f.dialHost(ctx, network, addr, f.opt.Host)
}

// dialHost is dial with the host used for default Kerberos SPN. A switched
// endpoint can therefore dial and negotiate against the new address without
// changing f.opt.Host (which is also read by non-switching callers).
func (f *Fs) dialHost(ctx context.Context, network, addr, host string) (c *conn, err error) {
	dialer := fshttp.NewDialer(ctx)
	selected := tunnel204.Load()
	if plan, ok := ctx.Value(routeKey217{}).(*Route217); ok && addr == plan.dest {
		selected = plan.next
	}
	if selected != nil {
		dialer.Control = selected.bindSelected204
	}
	tconn, err := dialer.DialContext(ctx, network, addr)
	if err != nil {
		return nil, err
	}
	defer func() {
		if err != nil {
			_ = tconn.Close()
		}
	}()

	pass := ""
	if f.opt.Pass != "" {
		pass, err = obscure.Reveal(f.opt.Pass)
		if err != nil {
			return nil, err
		}
	}

	d := &smb2.Dialer{}
	if f.opt.UseKerberos {
		cl, err := kerberosFactory.GetClient(f.opt.KerberosCCache)
		if err != nil {
			return nil, err
		}
		spn := f.opt.SPN
		if spn == "" {
			spn = "cifs/" + host
		}
		d.Initiator = &smb2.Krb5Initiator{Client: cl, TargetSPN: spn}
	} else {
		d.Initiator = &smb2.NTLMInitiator{
			User:        f.opt.User,
			Password:    pass,
			Domain:      f.opt.Domain,
			Workstation: f.opt.Workstation,
			TargetSPN:   f.opt.SPN,
		}
	}

	session, err := d.DialConn(ctx, tconn, addr)
	if err != nil {
		return nil, err
	}

	return &conn{
		route215: selected, smbSession: session, conn: &tconn}, nil
}

// conn encapsulates a SMB client and corresponding SMB client
type conn struct {
	route215   *route215
	leased35   bool
	conn       *net.Conn
	smbSession *smb2.Session
	smbShare   *smb2.Share
	shareName  string

	// Generation/endpoint are set when the connection is created. A returned
	// connection from an older generation must never enter the new pool.
	duoGen  uint64
	duoHost string
	duoPort string
	// Test-only close hook; nil in production.
	duoTestClose func() error
}

// Closes the connection
func (c *conn) close() (err error) {
	if c.duoTestClose != nil {
		return c.duoTestClose()
	}
	if c.smbShare != nil {
		err = c.smbShare.Umount()
	}
	sessionLogoffErr := c.smbSession.Logoff()
	if err != nil {
		return err
	}
	return sessionLogoffErr
}

// True if it's closed
func (c *conn) closed() bool {
	if c.duoTestClose != nil {
		return false
	}
	return c.smbSession.Echo() != nil
}

// Show that we are using a SMB session
//
// Call removeSession() when done
func (f *Fs) addSession() {
	f.sessions.Add(1)
}

// Show the SMB session is no longer in use
func (f *Fs) removeSession() {
	f.sessions.Add(-1)
}

// getSessions shows whether there are any sessions in use
func (f *Fs) getSessions() int32 {
	return f.sessions.Load()
}

// newConnectionTo opens one connection with an explicit endpoint and records
// the generation it belongs to. It does not read/replace the active endpoint.
func (f *Fs) newConnectionTo(ctx context.Context, share, host, port string, gen uint64) (c *conn, err error) {
	if duoNewConnectionHook != nil {
		c, err = duoNewConnectionHook(f, ctx, share, host, port, gen)
		if err == nil && c != nil {
			c.duoGen, c.duoHost, c.duoPort = gen, host, port
		}
		return c, err
	}
	c, err = f.dialHost(ctx, "tcp", net.JoinHostPort(host, port), host)
	if err != nil {
		return nil, fmt.Errorf("couldn't connect SMB: %w", err)
	}
	server := c.smbSession.DuoServerID35()
	st := duoStateFor(f)
	f.poolMu.Lock()
	if st.server35 == [16]byte{} && server != [16]byte{} {
		st.server35 = server
	}
	mismatch := st.server35 != server
	f.poolMu.Unlock()
	if mismatch {
		_ = c.close()
		return nil, ErrDuoIdentityMismatch
	}
	if share != "" {
		err = c.mountShare(share)
		if err != nil {
			_ = c.smbSession.Logoff()
			return nil, fmt.Errorf("couldn't initialize SMB: %w", err)
		}
	}
	c.duoGen, c.duoHost, c.duoPort = gen, host, port
	return c, nil
}

// Open a new connection to the SMB server using the currently published
// endpoint. Kept as the upstream-compatible entry point.
func (f *Fs) newConnection(ctx context.Context, share string) (c *conn, err error) {
	st := duoStateFor(f)
	f.poolMu.Lock()
	host, port, gen := duoActiveLocked(f, st)
	f.poolMu.Unlock()
	return f.newConnectionTo(ctx, share, host, port, gen)
}

// Ensure the specified share is mounted or the session is unmounted
func (c *conn) mountShare(share string) (err error) {
	if c.shareName == share {
		return nil
	}
	if c.smbShare != nil {
		err = c.smbShare.Umount()
		c.smbShare = nil
	}
	if err != nil {
		return
	}
	if share != "" {
		c.smbShare, err = c.smbSession.Mount(share)
		if err != nil {
			return
		}
	}
	c.shareName = share
	return nil
}

// Get a SMB connection from the pool, or open a new one.
//
// The read lock is held only for this acquisition (including a new dial). A
// switch takes the write lock, so it waits for in-progress acquisitions and
// blocks new ones while probing. Already borrowed connections do not hold this
// lock and continue running; putConnection below rejects their old generation.
func (f *Fs) getConnection(ctx context.Context, share string) (c *conn, err error) {
	st := duoStateFor(f)
	st.gate.RLock()
	defer st.gate.RUnlock()
	defer func() {
		if c != nil && err == nil {
			c.leased35 = true
			st.borrowed35.Add(1)
		}
	}()
	accounting.LimitTPS(ctx)
	f.poolMu.Lock()
	host, port, gen := duoActiveLocked(f, st)
	var discard []*conn
	for len(f.pool) > 0 {
		c = f.pool[0]
		f.pool = f.pool[1:]
		if c == nil || c.duoGen != gen || c.route215 != tunnel204.Load() {
			if c != nil {
				discard = append(discard, c)
			}
			c = nil
			continue
		}
		err = c.mountShare(share)
		if err == nil {
			break
		}
		fs.Debugf(f, "Discarding unusable SMB connection: %v", err)
		discard = append(discard, c)
		c = nil
	}
	f.poolMu.Unlock()
	for _, old := range discard {
		_ = old.close()
	}
	if c != nil {
		return c, nil
	}
	err = f.pacer.Call(func() (bool, error) {
		c, err = f.newConnectionTo(ctx, share, host, port, gen)
		if err != nil {
			return true, err
		}
		return false, nil
	})
	return c, err
}

// Return a SMB connection to the pool.
//
// It nils the pointed to connection out so it can't be reused. A connection
// created before a successful switch is closed instead of returning to the new
// pool; this prevents an old session from flowing back after DuoSwitch.
func (f *Fs) putConnection(pc **conn, err error) {
	if pc == nil {
		return
	}
	c := *pc
	if c == nil {
		return
	}
	*pc = nil
	if c.leased35 {
		c.leased35 = false
		defer duoStateFor(f).borrowed35.Add(-1)
	}
	if err != nil {
		// If not a regular SMB error then check the connection
		if !(errors.Is(err, os.ErrNotExist) || errors.Is(err, os.ErrExist) || errors.Is(err, os.ErrPermission)) {
			echoErr := c.smbSession.Echo()
			if echoErr != nil {
				fs.Debugf(f, "Connection failed, closing: %v", echoErr)
				_ = c.close()
				return
			}
			fs.Debugf(f, "Connection OK after error: %v", err)
		}
	}

	st := duoStateFor(f)
	f.poolMu.Lock()
	_, _, gen := duoActiveLocked(f, st)
	if c.duoGen != gen {
		f.poolMu.Unlock()
		fs.Debugf(f, "Discarding SMB connection from old endpoint generation")
		_ = c.close()
		return
	}
	f.pool = append(f.pool, c)
	if f.opt.IdleTimeout > 0 {
		f.drain.Reset(time.Duration(f.opt.IdleTimeout))
	}
	f.poolMu.Unlock()
}

// Drain the pool of any connections
func (f *Fs) drainPool(ctx context.Context) (err error) {
	f.poolMu.Lock()
	defer f.poolMu.Unlock()
	if sessions := f.getSessions(); sessions != 0 {
		fs.Debugf(f, "Not closing %d unused connections as %d sessions active", len(f.pool), sessions)
		if f.opt.IdleTimeout > 0 {
			f.drain.Reset(time.Duration(f.opt.IdleTimeout))
		}
		return nil
	}
	if f.opt.IdleTimeout > 0 {
		f.drain.Stop()
	}
	if len(f.pool) != 0 {
		fs.Debugf(f, "Closing %d unused connections", len(f.pool))
	}

	g, _ := errgroup.WithContext(ctx)
	for i, c := range f.pool {
		g.Go(func() (err error) {
			if !c.closed() {
				err = c.close()
			}
			f.pool[i] = nil
			return err
		})
	}
	err = g.Wait()
	f.pool = nil
	return err
}
