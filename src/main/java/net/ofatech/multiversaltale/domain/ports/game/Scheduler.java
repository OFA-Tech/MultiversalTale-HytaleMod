package net.ofatech.multiversaltale.domain.ports.game;

import java.time.Duration;

/** Runs work later or repeatedly, one piece at a time. Work runs off the world thread, so keep it short. */
public interface Scheduler {

    ScheduledTask schedule(Duration initialDelay, Duration period, Runnable work);

    ScheduledTask runLater(Duration delay, Runnable work);

    @FunctionalInterface
    interface ScheduledTask {
        void cancel();
    }
}
