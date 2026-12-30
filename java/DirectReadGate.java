package com.dsh.nascache;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Counts pending opens and active NasProvider proxy handles. Caller coordinates with Hub.TASK_LOCK. */
final class DirectReadGate {
    private final AtomicInteger open = new AtomicInteger();

    Lease enter() {
        open.incrementAndGet();
        return new Lease();
    }

    boolean busy() {
        return open.get() > 0;
    }

    int count() {
        return open.get();
    }

    final class Lease implements AutoCloseable {
        private final AtomicBoolean closed = new AtomicBoolean();

        @Override public void close() {
            if (closed.compareAndSet(false, true)) open.decrementAndGet();
        }
    }
}
