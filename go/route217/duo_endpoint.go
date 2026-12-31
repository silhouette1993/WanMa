//go:build duo_evict

package smb

import (
	"context"
	"errors"
	"fmt"
	"net"
	"strconv"
	"strings"
	"time"

	smb2 "github.com/cloudsoda/go-smb2"
)

var (
	// ErrDuoIdentityUnavailable means the server did not return enough
	// server-issued metadata to prove continuity. It is never treated as a
	// match.
	ErrDuoIdentityUnavailable = errors.New("duo: same-NAS evidence unavailable")
	// ErrDuoIdentityMismatch means the two endpoints did not describe the same
	// server-side Roms object.
	ErrDuoIdentityMismatch = errors.New("duo: new endpoint is not the same NAS")
)

// DuoIdentityVerifierFunc is an optional, explicit stronger identity check
// (for example a future endpoint34/SMB server-GUID witness). It is additive:
// the built-in server-issued FileId/timestamp evidence must still match. A nil
// callback does not mean "allow": the built-in check remains mandatory and
// fails closed when evidence is missing or different.
type DuoIdentityVerifierFunc func(old, new DuoIdentityEvidence) error

// DuoIdentityVerifier may be set before a switch by the application for an
// additional policy check. It can only reject; returning nil cannot bypass the
// built-in evidence comparison in duoVerifySameNAS.
var DuoIdentityVerifier DuoIdentityVerifierFunc

// Read the active backend endpoint, never its String (which includes the user).
// The value is the switch-published endpoint, not a stale initial f.opt.
func (f *Fs) DuoEndpoint() (string, string) {
	st := duoStateFor(f)
	f.poolMu.Lock()
	host, port, _ := duoActiveLocked(f, st)
	f.poolMu.Unlock()
	return host, port
}

// DuoSwitch changes only the SMB dial endpoint for the same server and keeps
// the VFS mounted. The caller is responsible for user confirmation, ensuring
// VFS idle/quiescence, and committing its own configuration transaction.
//
// The switch takes the per-Fs gate write lock. New getConnection calls wait on
// it; an acquisition already in progress finishes first. Already-borrowed
// sessions do not take this gate and are not closed here: old-generation
// returns are rejected by putConnection, while their in-flight work may finish.
//
// Both the old and new endpoints are independently opened read-only. Only the
// fixed Roms directory is opened for metadata (never its contents or a full
// recursive scan). Identity requires matching server-issued FileId plus
// create/write/change timestamps; missing evidence fails closed. On any error
// the old pool, generation and published endpoint are unchanged.
func (f *Fs) DuoSwitch(ctx context.Context, oldHost, oldPort, newHost, newPort, share string) error {
	if ctx == nil {
		ctx = context.Background()
	}
	if share == "" || strings.ContainsAny(share, `/\`) {
		return fmt.Errorf("duo switch: invalid share name")
	}
	oldPortN, err := strconv.Atoi(oldPort)
	if err != nil || oldPortN < 1 || oldPortN > 65535 || strconv.Itoa(oldPortN) != oldPort {
		return fmt.Errorf("duo switch: invalid old port")
	}
	newPortN, err := strconv.Atoi(newPort)
	if err != nil || newPortN < 1 || newPortN > 65535 || strconv.Itoa(newPortN) != newPort {
		return fmt.Errorf("duo switch: invalid new port")
	}
	if oldHost == "" || newHost == "" {
		return fmt.Errorf("duo switch: empty host")
	}

	st := duoStateFor(f)
	if !st.gate.TryLock() {
		return errors.New("SMB operation in progress")
	}
	defer st.gate.Unlock()
	if st.borrowed35.Load() != 0 || f.getSessions() != 0 {
		return errors.New("SMB handle in use")
	}

	f.poolMu.Lock()
	activeHost, activePort, _ := duoActiveLocked(f, st)
	f.poolMu.Unlock()
	if !strings.EqualFold(activeHost, oldHost) || activePort != oldPort {
		return fmt.Errorf("duo switch: old endpoint does not match active endpoint")
	}

	probe := duoProbeTargetHook
	if probe == nil {
		probe = func(ctx context.Context, f *Fs, host, port, share string) (DuoIdentityEvidence, error) {
			return f.duoProbeEndpoint(ctx, host, port, share)
		}
	}
	// Probe both endpoints independently of the pool. No getConnection is
	// needed here, so a switch cannot deadlock against its own barrier.
	oldEv, err := probe(ctx, f, activeHost, activePort, share)
	if err != nil {
		return fmt.Errorf("duo switch: old endpoint proof: %w", err)
	}
	f.poolMu.Lock()
	pinned := st.server35
	f.poolMu.Unlock()
	if pinned != [16]byte{} && pinned != oldEv.ServerID {
		return ErrDuoIdentityMismatch
	}
	newEv, err := probe(ctx, f, newHost, newPort, share)
	if err != nil {
		return fmt.Errorf("duo switch: new endpoint proof: %w", err)
	}
	if err := ctx.Err(); err != nil {
		return err
	}
	if err := duoVerifySameNAS(oldEv, newEv); err != nil {
		return err
	}

	if plan, ok := ctx.Value(routeKey217{}).(*Route217); ok {
		if ctx.Err() != nil || plan.old != tunnel204.Load() || !plan.commit() {
			return errors.New("address not saved")
		}
		// All route mutations are serialized by the UID-authenticated control listener.
		tunnel204.Store(plan.next)
	}
	// Publish endpoint, bump generation and detach the old idle pool under the
	// same poolMu. No failure path above reaches this block.
	f.poolMu.Lock()
	oldPool := f.pool
	f.pool = nil
	st.server35 = newEv.ServerID
	st.gen++
	st.host = newHost
	st.port = newPort
	st.init = true
	f.poolMu.Unlock()

	// Idle old connections are ours to close now. Borrowed old connections are
	// not in oldPool; they remain usable and will be closed on old-gen return.
	deadline35 := time.Now().Add(500 * time.Millisecond)
	for _, c := range oldPool {
		if c != nil {
			if c.conn != nil {
				_ = (*c.conn).SetDeadline(deadline35)
			}
			_ = c.close()
		}
	}
	return nil
}

// duoVerifySameNAS compares server-issued metadata for the same fixed Roms
// object. It does not use directory names, reflection, credentials, or file
// contents. Presence of FileId and nonzero creation time are required.
func duoVerifySameNAS(oldEv, newEv DuoIdentityEvidence) error {
	if oldEv.ServerID == [16]byte{} || newEv.ServerID != oldEv.ServerID || oldEv.Share == "" || oldEv.Share != newEv.Share {
		return ErrDuoIdentityMismatch
	}
	if oldEv.FileID == 0 || newEv.FileID == 0 {
		return fmt.Errorf("%w: SMB server did not supply a Roms FileId", ErrDuoIdentityUnavailable)
	}
	if oldEv.CreationTime.IsZero() || newEv.CreationTime.IsZero() {
		return fmt.Errorf("%w: SMB server did not supply Roms creation time", ErrDuoIdentityUnavailable)
	}
	if !oldEv.IsDir || !newEv.IsDir ||
		oldEv.FileID != newEv.FileID ||
		!oldEv.CreationTime.Equal(newEv.CreationTime) ||
		!oldEv.LastWriteTime.Equal(newEv.LastWriteTime) ||
		!oldEv.ChangeTime.Equal(newEv.ChangeTime) {
		return fmt.Errorf("%w: Roms server metadata differs", ErrDuoIdentityMismatch)
	}
	if DuoIdentityVerifier != nil {
		if err := DuoIdentityVerifier(oldEv, newEv); err != nil {
			return fmt.Errorf("duo identity verifier rejected: %w", err)
		}
	}
	return nil
}

// duoProbeEndpoint opens one independent, read-only SMB session to the given
// endpoint, opens only share/Roms, and reads its metadata. It never lists the
// tree, reads file contents, mutates state, or borrows a pooled connection.
func (f *Fs) duoProbeEndpoint(ctx context.Context, host, port, share string) (ev DuoIdentityEvidence, err error) {
	c, err := f.dialHost(ctx, "tcp", net.JoinHostPort(host, port), host)
	if err != nil {
		return ev, err
	}
	defer func() { _ = c.close() }()
	if deadline, ok := ctx.Deadline(); ok && c.conn != nil {
		if err := (*c.conn).SetDeadline(deadline); err != nil {
			return ev, err
		}
	}
	if err := c.mountShare(share); err != nil {
		return ev, err
	}
	duoRomsPath := strings.TrimPrefix(f.Root(), share+"/")
	if duoRomsPath == "" || duoRomsPath == f.Root() {
		return ev, ErrDuoIdentityUnavailable
	}
	file, err := c.smbShare.Open(f.toSambaPath(duoRomsPath))
	if err != nil {
		return ev, fmt.Errorf("open %s: %w", duoRomsPath, err)
	}
	defer func() { _ = file.Close() }()
	fi, err := file.Stat()
	if err != nil {
		return ev, fmt.Errorf("stat %s: %w", duoRomsPath, err)
	}
	st, ok := fi.(*smb2.FileStat)
	if !ok {
		return ev, fmt.Errorf("%w: unexpected SMB stat type", ErrDuoIdentityUnavailable)
	}
	ev = DuoIdentityEvidence{ServerID: c.smbSession.DuoServerID35(),
		Host:          host,
		Port:          port,
		Share:         share,
		IsDir:         st.IsDir(),
		FileID:        st.FileId,
		CreationTime:  st.CreationTime,
		LastWriteTime: st.LastWriteTime,
		ChangeTime:    st.ChangeTime,
	}
	if ev.FileID == 0 || ev.CreationTime.IsZero() {
		return ev, fmt.Errorf("%w: SMB server omitted Roms FileId or creation time", ErrDuoIdentityUnavailable)
	}
	if !ev.IsDir {
		return ev, fmt.Errorf("%w: Roms is not a directory", ErrDuoIdentityMismatch)
	}
	return ev, nil
}
