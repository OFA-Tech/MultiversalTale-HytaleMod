package net.ofatech.multiversaltale.domain.model.sky;

import net.ofatech.sciencecore.domain.science.Constants;
import net.ofatech.sciencecore.domain.science.Unit;

/** From one full moon to the next, in Hytale days. */
public enum Month {
    /** Fits Hytale's own five moon pictures. */
    FIVE(5),
    NINE(9),
    TWENTY_NINE(29),
    REAL(Unit.DAY.fromSi(Constants.MOON_MONTH));

    private final double days;

    Month(double days) {
        this.days = days;
    }

    public double days() {
        return days;
    }
}
