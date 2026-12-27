package net.ofatech.multiversaltale.domain.model.space;

import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * The speed a floating player should have, checked once a second against how they really moved.
 *
 * @param speed blocks/s
 * @param from where the running check began
 * @param seconds how long it has been running
 */
public record Course(Vec speed, Vec from, double seconds) {

    private static final double CHECK_SECONDS = 1;

    /** Slower than this share of the speed means something is in the way. Lag alone costs less. */
    private static final double BLOCKED = 0.5;

    public Course(Vec speed, Vec position) {
        this(speed, position, 0);
    }

    public Course withSpeed(Vec next, Vec position) {
        return next.equals(speed) ? this : new Course(next, position);
    }

    public Course after(Vec position, double passed) {
        double time = seconds + passed;
        if (time < CHECK_SECONDS) {
            return new Course(speed, from, time);
        }
        Vec real = position.minus(from).times(1 / time);
        return new Course(real.length() < speed.length() * BLOCKED ? real : speed, position);
    }
}
