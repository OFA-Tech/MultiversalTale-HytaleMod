package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import net.ofatech.multiversaltale.application.component.ModTask;
import net.ofatech.multiversaltale.application.component.TaskSchedule;

/** Writes what is kept per player off the world threads, so a crash loses at most 30 seconds. */
@AutoService(ModTask.class)
public final class KeptSaveTask implements ModTask {

    private final DriftModule drifting;
    private final DangerModule dangers;

    private final Travel travel;

    public KeptSaveTask(DriftModule drifting, DangerModule dangers, Travel travel) {
        this.travel = travel;
        this.drifting = drifting;
        this.dangers = dangers;
    }

    @Override
    public TaskSchedule schedule() {
        return TaskSchedule.every(Duration.ofSeconds(30));
    }

    @Override
    public void run() {
        drifting.saveKept();
        dangers.saveKept();
        travel.saveKept();
    }

    @Override
    public boolean runOnShutdown() {
        return true;
    }
}
