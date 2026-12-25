package net.ofatech.multiversaltale.application.component;

import java.util.concurrent.locks.ReentrantLock;

/** The one-at-a-time of our timers: every timed task runs inside it. */
public final class Turn {

    private final ReentrantLock lock = new ReentrantLock(true);

    public void run(Runnable work) {
        lock.lock();
        try {
            work.run();
        } finally {
            lock.unlock();
        }
    }

    /** Whether this thread is in it, so that whatever it waits for holds up all our timers. */
    public boolean held() {
        return lock.isHeldByCurrentThread();
    }
}
