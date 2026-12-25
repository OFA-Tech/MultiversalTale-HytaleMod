package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.sciencecore.domain.science.Calculations;

/**
 * How far the Moon may be from the line through Sun and Earth, in degrees.
 *
 * @param total for the whole Moon to be dark
 * @param tilt of the Moon's orbit
 * @param sun half the width of the Sun in the sky
 * @param moon half the width of the Moon in the sky
 */
public record EclipseLimits(double solar, double lunar, double total, double tilt, double sun, double moon) {

    /** @return empty if a size or distance is unknown, because nothing is guessed */
    public static Optional<EclipseLimits> of(SkyBody sun, SkyBody earth, SkyBody moon) {
        if (!(sun.radius() instanceof Fact.Known<Double> sunRadius
                && earth.radius() instanceof Fact.Known<Double> earthRadius
                && moon.radius() instanceof Fact.Known<Double> moonRadius
                && earth.orbit().map(Orbit::distance).orElse(null) instanceof Fact.Known<Double> sunDistance
                && moon.orbit().map(Orbit::distance).orElse(null) instanceof Fact.Known<Double> moonDistance
                && moon.orbit().map(Orbit::tilt).orElse(null) instanceof Fact.Known<Double> tilt)) {
            return Optional.empty();
        }
        double sunSeen = seen(sunRadius.value(), sunDistance.value());
        double moonSeen = seen(moonRadius.value(), moonDistance.value());
        double fromMoon = seen(earthRadius.value(), moonDistance.value());
        double fromSun = seen(earthRadius.value(), sunDistance.value());
        double shadow = fromMoon + fromSun - sunSeen;
        return Optional.of(new EclipseLimits(
                fromMoon - fromSun + sunSeen + moonSeen,
                shadow + moonSeen,
                shadow - moonSeen,
                tilt.value(),
                sunSeen,
                moonSeen));
    }

    /** Half the width something has in the sky, in degrees. */
    private static double seen(double radius, double distance) {
        return radius <= distance
                ? Math.toDegrees(Calculations.get().light().apparentRadius(radius, distance))
                : Double.NaN;
    }
}
