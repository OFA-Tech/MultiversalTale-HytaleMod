package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.server.core.task.TaskRegistry;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import net.ofatech.multiversaltale.application.event.Safely;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Schedules through the plugin's task registry, so Hytale cancels every task on unload. */
public final class HytaleScheduler implements Scheduler {

    private final TaskRegistry tasks;
    private final Log log;
    // Hytale runs timed tasks in parallel since 0.8; the services behind them expect one at a time.
    private final ReentrantLock turn = new ReentrantLock(true);

    public HytaleScheduler(TaskRegistry tasks, Log log) {
        this.tasks = tasks;
        this.log = log;
    }

    @Override
    public ScheduledTask schedule(Duration initialDelay, Duration period, Runnable work) {
        var future = tasks.scheduleAtFixedRate(
                safe(work), initialDelay.toMillis(), period.toMillis(), TimeUnit.MILLISECONDS);
        return () -> future.cancel(false);
    }

    @Override
    public ScheduledTask runLater(Duration delay, Runnable work) {
        var future = tasks.schedule(safe(work), delay.toMillis(), TimeUnit.MILLISECONDS);
        return () -> future.cancel(false);
    }

    private Runnable safe(Runnable work) {
        return Safely.run(
                () -> {
                    turn.lock();
                    try {
                        work.run();
                    } finally {
                        turn.unlock();
                    }
                },
                log);
    }
}
