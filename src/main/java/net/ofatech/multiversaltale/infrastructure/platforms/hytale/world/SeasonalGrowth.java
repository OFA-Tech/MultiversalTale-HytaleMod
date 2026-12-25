package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.DoubleSupplier;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** What {@link HytaleCrops} decides without the game, so that tests can reach it. */
final class SeasonalGrowth {

    private final Log log;
    private final AtomicBoolean failed = new AtomicBoolean();

    enum Step {
        KEEP,
        LOAD,
        TAKE_OUT,
        TAKE_OUT_AND_LOAD
    }

    SeasonalGrowth(Log log) {
        this.log = log;
    }

    double of(double hytales, DoubleSupplier season) {
        // Hytale sets the crop's next tick after the modifiers, so a throw could leave a crop without one.
        try {
            double factor = season.getAsDouble();
            return factor > 0 && Double.isFinite(factor) ? hytales * Math.clamp(factor, 0.1, 5) : hytales;
        } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
            if (!failed.getAndSet(true)) {
                log.error("Seasons do not change a crop: our part of its growth failed", e);
            }
            return hytales;
        }
    }

    static Step step(Object active, boolean oursActive, Object wrapped, Object under) {
        if (active == null) {
            return Step.KEEP;
        }
        if (oursActive) {
            if (under == null) {
                return Step.TAKE_OUT;
            }
            return under == wrapped ? Step.KEEP : Step.LOAD;
        }
        // Another pack lies over ours, or ours is not loaded yet.
        return under == active ? Step.LOAD : Step.TAKE_OUT_AND_LOAD;
    }
}
