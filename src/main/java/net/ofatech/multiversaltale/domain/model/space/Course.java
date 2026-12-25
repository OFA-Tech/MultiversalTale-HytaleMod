package net.ofatech.multiversaltale.domain.model.space;

import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * The speed a floating player should have, checked once a second against how they really moved.
 *
 * @param speed blocks/s
 * @param from where the running check began
 * @param seconds how long it has been running
 * @param gained speed added by pulls since it began
 */
public record Course(Vec speed, Vec from, double seconds, Vec gained) {

    private static final double CHECK_SECONDS = 1;

    /** Slower than this share of the speed means something is in the way. Lag alone costs less. */
    private static final double BLOCKED = 0.5;

    public Course(Vec speed, Vec position) {
        this(speed, position, 0, Vec.ZERO);
    }

    public Course withSpeed(Vec next, Vec position) {
        return next.equals(speed) ? this : new Course(next, position);
    }

    public Course pulled(Vec change) {
        return new Course(speed.plus(change), from, seconds, gained.plus(change));
    }

    public Course after(Vec position, double passed) {
        double time = seconds + passed;
        if (time < CHECK_SECONDS) {
            return new Course(speed, from, time, gained);
        }
        Vec real = position.minus(from).times(1 / time);
        // A pull speeds them up during the check, so what they really moved is compared with the mean.
        Vec mean = speed.minus(gained.times(0.5));
        return new Course(real.length() < mean.length() * BLOCKED ? real : speed, position);
    }
}
