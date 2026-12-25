package net.ofatech.multiversaltale.domain.model.place;

import java.time.LocalDateTime;
import java.time.temporal.ChronoField;

/**
 * Where Hytale's sun stands. Its own {@code getSunDirection} is the direction of the light for shadows, which always
 * points down, and needs the date it keeps for the world's thread.
 */
public final class Sun {

    private static final double SUNRISE = 4.8;
    private static final double SUNSET = 19.2;

    private Sun() {}

    /** A vector of length 1 to the sun, above the horizon while its y is positive. */
    public static Vec at(LocalDateTime time) {
        double hour = time.get(ChronoField.SECOND_OF_DAY) / 3600.0;
        double angle = Math.PI
                * (hour < SUNRISE
                        ? (hour - SUNRISE) / (24 - SUNSET + SUNRISE)
                        : hour > SUNSET
                                ? (hour - 24 - SUNRISE) / (24 - SUNSET + SUNRISE)
                                : (hour - SUNRISE) / (SUNSET - SUNRISE));
        return new Vec(Math.cos(angle), 2 * Math.sin(angle), Math.sin(angle)).withLength(1);
    }
}
