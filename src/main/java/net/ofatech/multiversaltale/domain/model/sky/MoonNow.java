package net.ofatech.multiversaltale.domain.model.sky;

/**
 * The moon of a world at this moment.
 *
 * @param phase the one players see in the sky
 * @param lit how much of the drawn moon is lit, from 0 to 1
 * @param up whether it is in the sky now
 * @param trueAngle degrees past new moon by the orbits, from 0 to just below 360; Hytale's own pictures do not always match it
 */
public record MoonNow(MoonPhase phase, double lit, boolean up, double trueAngle) {

    public boolean growing() {
        return phase.growing();
    }
}
