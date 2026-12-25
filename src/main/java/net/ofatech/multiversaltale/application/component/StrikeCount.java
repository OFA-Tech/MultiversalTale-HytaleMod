package net.ofatech.multiversaltale.application.component;

import java.util.concurrent.atomic.AtomicInteger;

/** Ends what another mod offers after five calls in a row that fail or are slow. */
public final class StrikeCount {

    public static final int OUT = 5;

    private final AtomicInteger bad = new AtomicInteger();
    private volatile boolean off;

    /** True when this call switched it off. */
    public boolean count(boolean good) {
        if (good) {
            bad.set(0);
        } else if (bad.incrementAndGet() >= OUT && !off) {
            off = true;
            return true;
        }
        return false;
    }

    public boolean off() {
        return off;
    }
}
