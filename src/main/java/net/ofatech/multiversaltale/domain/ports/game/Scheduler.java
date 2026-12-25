package net.ofatech.multiversaltale.domain.ports.game;

import java.time.Duration;

/** Runs work later or repeatedly, one piece at a time. Work runs off the world thread, so keep it short. */
public interface Scheduler {

    ScheduledTask schedule(Duration initialDelay, Duration period, Runnable work);

    ScheduledTask runLater(Duration delay, Runnable work);

    /** Whether this thread runs one of these pieces right now, so that whatever blocks it blocks the rest. */
    default boolean inTurn() {
        return false;
    }

    @FunctionalInterface
    interface ScheduledTask {
        void cancel();
    }
}
