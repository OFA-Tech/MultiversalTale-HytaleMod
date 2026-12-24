package net.ofatech.multiversaltale.domain.model.sky;

/** The eight phases in the order they come. */
public enum MoonPhase {
    NEW,
    WAXING_CRESCENT,
    FIRST_QUARTER,
    WAXING_GIBBOUS,
    FULL,
    WANING_GIBBOUS,
    LAST_QUARTER,
    WANING_CRESCENT;

    /** The nearest phase. The picture, the API and the events all take the name from here. */
    public static MoonPhase at(double angle) {
        return values()[Math.floorMod((int) Math.floor((angle + 22.5) / 45), 8)];
    }

    /** Degrees past new moon. */
    public double angle() {
        return ordinal() * 45.0;
    }

    public boolean growing() {
        return this == WAXING_CRESCENT || this == FIRST_QUARTER || this == WAXING_GIBBOUS;
    }
}
