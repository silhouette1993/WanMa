//go:build duo_evict

package smb

import (
	"context"
	"errors"
	"testing"
	"time"

	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/lib/pacer"
)

type duoTestClock struct {
	created, modified, changed time.Time
}

func testEvidence(host, port, share string, id uint64) DuoIdentityEvidence {
	base := time.Date(2024, 1, 2, 3, 4, 5, 0, time.UTC)
	return DuoIdentityEvidence{ServerID: [16]byte{42},
		Host: host, Port: port, Share: share, IsDir: true, FileID: id,
		CreationTime: base, LastWriteTime: base.Add(time.Hour), ChangeTime: base.Add(2 * time.Hour),
	}
}

func newSwitchTestFs() *Fs {
	return &Fs{opt: Options{Host: "old.nas.test", Port: "445"}}
}

func withProbe(t *testing.T, fn func(context.Context, *Fs, string, string, string) (DuoIdentityEvidence, error)) {
	t.Helper()
	old := duoProbeTargetHook
	duoProbeTargetHook = fn
	t.Cleanup(func() { duoProbeTargetHook = old })
}

func TestDuoEndpointInitialAndSwitchSuccess(t *testing.T) {
	f := newSwitchTestFs()
	if h, p := f.DuoEndpoint(); h != "old.nas.test" || p != "445" {
		t.Fatalf("initial endpoint %q %q", h, p)
	}
	closedIdle, closedBorrowed := 0, 0
	idle := &conn{duoTestClose: func() error { closedIdle++; return nil }}
	borrowed := &conn{duoTestClose: func() error { closedBorrowed++; return nil }}
	st := duoStateFor(f)
	f.poolMu.Lock()
	f.pool = []*conn{idle}
	genBefore := st.gen
	f.poolMu.Unlock()

	oldEv := testEvidence("old.nas.test", "445", "shareX", 42)
	newEv := testEvidence("new.nas.test", "1445", "shareX", 42)
	var hosts []string
	withProbe(t, func(_ context.Context, _ *Fs, host, port, share string) (DuoIdentityEvidence, error) {
		hosts = append(hosts, host+":"+port+":"+share)
		if host == "old.nas.test" {
			return oldEv, nil
		}
		return newEv, nil
	})
	oldVerifier := DuoIdentityVerifier
	DuoIdentityVerifier = nil
	defer func() { DuoIdentityVerifier = oldVerifier }()

	if err := f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "1445", "shareX"); err != nil {
		t.Fatalf("switch: %v", err)
	}
	if h, p := f.DuoEndpoint(); h != "new.nas.test" || p != "1445" {
		t.Fatalf("endpoint after switch %q %q", h, p)
	}
	if len(hosts) != 2 || hosts[0] != "old.nas.test:445:shareX" || hosts[1] != "new.nas.test:1445:shareX" {
		t.Fatalf("probe targets %v", hosts)
	}
	f.poolMu.Lock()
	poolLen := len(f.pool)
	genAfter := st.gen
	f.poolMu.Unlock()
	if poolLen != 0 || genAfter != genBefore+1 || closedIdle != 1 || closedBorrowed != 0 {
		t.Fatalf("after switch pool=%d gen=%d idleClosed=%d borrowedClosed=%d", poolLen, genAfter, closedIdle, closedBorrowed)
	}
	// An old borrowed connection returning after the swap must be closed, not
	// placed in the new generation pool.
	borrowed.duoGen = genBefore
	f.putConnection(&borrowed, nil)
	f.poolMu.Lock()
	poolLen = len(f.pool)
	f.poolMu.Unlock()
	if poolLen != 0 || closedBorrowed != 1 {
		t.Fatalf("old return leaked pool=%d borrowedClosed=%d", poolLen, closedBorrowed)
	}
}

func TestDuoSwitchFailurePreservesOldPool(t *testing.T) {
	for _, tc := range []struct {
		name  string
		newEv DuoIdentityEvidence
		err   error
	}{
		{name: "probe-error", err: errors.New("new endpoint unavailable")},
		{name: "file-id-mismatch", newEv: testEvidence("new.nas.test", "445", "shareX", 99)},
		{name: "missing-id", newEv: func() DuoIdentityEvidence {
			e := testEvidence("new.nas.test", "445", "shareX", 42)
			e.FileID = 0
			return e
		}()},
	} {
		t.Run(tc.name, func(t *testing.T) {
			f := newSwitchTestFs()
			closed := 0
			c := &conn{duoTestClose: func() error { closed++; return nil }}
			st := duoStateFor(f)
			f.poolMu.Lock()
			f.pool = []*conn{c}
			gen := st.gen
			f.poolMu.Unlock()
			oldEv := testEvidence("old.nas.test", "445", "shareX", 42)
			withProbe(t, func(_ context.Context, _ *Fs, host, p, s string) (DuoIdentityEvidence, error) {
				if host == "old.nas.test" {
					return oldEv, nil
				}
				if tc.err != nil {
					return DuoIdentityEvidence{}, tc.err
				}
				return tc.newEv, nil
			})
			err := f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "444", "shareX")
			if err == nil {
				t.Fatal("expected switch error")
			}
			if h, p := f.DuoEndpoint(); h != "old.nas.test" || p != "445" {
				t.Fatalf("endpoint changed on failure %q %q", h, p)
			}
			f.poolMu.Lock()
			poolLen := len(f.pool)
			genAfter := st.gen
			f.poolMu.Unlock()
			if poolLen != 1 || f.pool[0] != c || genAfter != gen || closed != 0 {
				t.Fatalf("old pool was changed: len=%d gen=%d/%d closed=%d", poolLen, genAfter, gen, closed)
			}
		})
	}
}

func TestDuoSwitchRejectsWrongActiveEndpointAndVerifier(t *testing.T) {
	f := newSwitchTestFs()
	oldEv := testEvidence("old.nas.test", "445", "shareX", 42)
	newEv := testEvidence("new.nas.test", "445", "shareX", 42)
	withProbe(t, func(_ context.Context, _ *Fs, host, p, s string) (DuoIdentityEvidence, error) {
		if host == "old.nas.test" {
			return oldEv, nil
		}
		return newEv, nil
	})
	if err := f.DuoSwitch(context.Background(), "wrong.nas.test", "445", "new.nas.test", "445", "shareX"); err == nil {
		t.Fatal("wrong old endpoint must fail")
	}
	oldVerifier := DuoIdentityVerifier
	DuoIdentityVerifier = func(old, new DuoIdentityEvidence) error { return errors.New("external witness mismatch") }
	defer func() { DuoIdentityVerifier = oldVerifier }()
	if err := f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "445", "shareX"); err == nil {
		t.Fatal("verifier rejection must fail")
	}
	if h, p := f.DuoEndpoint(); h != "old.nas.test" || p != "445" {
		t.Fatalf("endpoint changed after reject %q %q", h, p)
	}
}

func TestDuoSwitchBlocksNewGetConnectionNotReturnedPool(t *testing.T) {
	f := newSwitchTestFs()
	started := make(chan struct{})
	release := make(chan struct{})
	withProbe(t, func(ctx context.Context, _ *Fs, host, p, s string) (DuoIdentityEvidence, error) {
		if host == "old.nas.test" {
			close(started)
			<-release
			return DuoIdentityEvidence{}, errors.New("probe cancelled by fixture")
		}
		return testEvidence("new.nas.test", "445", s, 42), nil
	})
	oldHit := 0
	oldHook := duoNewConnectionHook
	duoNewConnectionHook = func(_ *Fs, _ context.Context, share, host, port string, gen uint64) (*conn, error) {
		oldHit++
		return nil, errors.New("new dial must not be reached while blocked")
	}
	defer func() { duoNewConnectionHook = oldHook }()

	switchDone := make(chan error, 1)
	go func() {
		switchDone <- f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "445", "shareX")
	}()
	<-started
	// A new acquisition started while the switch is probing must wait on the
	// gate. Add a valid old-generation pooled conn while it waits: after the
	// failed switch releases the gate, getConnection must return that conn
	// without dialing.
	oldConn := &conn{duoTestClose: func() error { return nil }, shareName: "shareX"}
	st := duoStateFor(f)
	f.poolMu.Lock()
	f.pool = []*conn{oldConn}
	oldConn.duoGen = st.gen
	f.poolMu.Unlock()
	getDone := make(chan *conn, 1)
	getErr := make(chan error, 1)
	go func() {
		c, err := f.getConnection(context.Background(), "shareX")
		getDone <- c
		getErr <- err
	}()
	select {
	case <-getDone:
		t.Fatal("new getConnection was not blocked by switch gate")
	case <-time.After(40 * time.Millisecond):
	}
	close(release)
	if err := <-switchDone; err == nil {
		t.Fatal("fixture switch should fail after probe release")
	}
	select {
	case c := <-getDone:
		if c != oldConn {
			t.Fatalf("getConnection returned %v, want pooled old conn", c)
		}
	case <-time.After(2 * time.Second):
		t.Fatal("getConnection did not resume after failed switch")
	}
	if err := <-getErr; err != nil {
		t.Fatalf("getConnection after failed switch: %v", err)
	}
	if oldHit != 0 {
		t.Fatalf("new dial occurred during switch")
	}
}

func TestDuoSwitchRejectsThenAllowsAfterRelease(t *testing.T) {
	f := newSwitchTestFs()
	f.pacer = fs.NewPacer(context.Background(), pacer.NewDefault(pacer.MinSleep(time.Millisecond), pacer.MaxSleep(10*time.Millisecond)))
	dialStarted := make(chan struct{})
	releaseDial := make(chan struct{})
	oldHook := duoNewConnectionHook
	duoNewConnectionHook = func(_ *Fs, _ context.Context, share, host, port string, gen uint64) (*conn, error) {
		close(dialStarted)
		<-releaseDial
		return &conn{shareName: share}, nil
	}
	defer func() { duoNewConnectionHook = oldHook }()
	getDone := make(chan *conn, 1)
	go func() {
		c, _ := f.getConnection(context.Background(), "shareX")
		getDone <- c
	}()
	<-dialStarted // acquisition holds the read side while its dial is in progress

	probeCalled := make(chan struct{}, 1)
	oldEv := testEvidence("old.nas.test", "445", "shareX", 42)
	newEv := testEvidence("new.nas.test", "445", "shareX", 42)
	withProbe(t, func(_ context.Context, _ *Fs, host, p, s string) (DuoIdentityEvidence, error) {
		select {
		case probeCalled <- struct{}{}:
		default:
		}
		if host == "old.nas.test" {
			return oldEv, nil
		}
		return newEv, nil
	})
	switchDone := make(chan error, 1)
	go func() {
		switchDone <- f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "445", "shareX")
	}()
	select {
	case <-probeCalled:
		t.Fatal("switch started probing before an in-progress acquisition finished")
	case <-time.After(40 * time.Millisecond):
	}
	close(releaseDial)
	c := <-getDone
	if c == nil {
		t.Fatal("in-progress acquisition returned nil")
	}
	if err := <-switchDone; err == nil || err.Error() != "SMB operation in progress" {
		t.Fatal(err)
	}
	if e := f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "445", "shareX"); e == nil || e.Error() != "SMB handle in use" {
		t.Fatal(e)
	}
	closed := 0
	c.duoTestClose = func() error { closed++; return nil }
	f.putConnection(&c, nil)
	if e := f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "445", "shareX"); e != nil {
		t.Fatal(e)
	}
	f.poolMu.Lock()
	poolLen := len(f.pool)
	f.poolMu.Unlock()
	if poolLen != 0 || closed != 1 {
		t.Fatalf("in-progress old conn leaked pool=%d closed=%d", poolLen, closed)
	}
}

func TestDuoExtra35(t *testing.T) {
	a := testEvidence("one", "445", "Roms", 23)
	b := a
	b.ServerID = [16]byte{43}
	if duoVerifySameNAS(a, b) == nil {
		t.Fatal("different NAS accepted")
	}
	a.ServerID = [16]byte{}
	if duoVerifySameNAS(a, a) == nil {
		t.Fatal("empty GUID accepted")
	}
	f := newSwitchTestFs()
	st := duoStateFor(f)
	st.borrowed35.Store(1)
	if e := f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "445", "shareX"); e == nil || e.Error() != "SMB handle in use" {
		t.Fatal(e)
	}
	st.borrowed35.Store(0)
	st.gate.RLock()
	defer st.gate.RUnlock()
	if e := f.DuoSwitch(context.Background(), "old.nas.test", "445", "new.nas.test", "445", "shareX"); e == nil || e.Error() != "SMB operation in progress" {
		t.Fatal(e)
	}
}
