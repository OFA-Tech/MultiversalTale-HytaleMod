package net.ofatech.multiversaltale.domain.model.space;

import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * Where a floating player is and how they move.
 *
 * @param speed blocks/s
 */
public record Drift(Vec position, Vec speed) {

    /** blocks/s. */
    static final double PUSH = 0.5;

    /** The thrusters take nobody above it, but speed gained elsewhere is kept. */
    static final double TOP_SPEED = 20;

    public Drift pushed(Vec look) {
        Vec next = speed.plus(look.withLength(PUSH));
        double limit = Math.max(TOP_SPEED, speed.length());
        return new Drift(position, next.length() > limit ? next.withLength(limit) : next);
    }

    public Drift braked() {
        return new Drift(position, speed.withLength(Math.max(0, speed.length() - PUSH)));
    }
}
