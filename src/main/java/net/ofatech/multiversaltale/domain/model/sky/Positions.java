package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * Where the bodies stand, in km from the Sun, on one flat plane: circles or ovals, all starting at one angle at the world's
 * first midnight, which is a game rule. It follows from the time alone.
 */
public final class Positions {

    public static final String SUN = "multiversaltale:sun";
    public static final String EARTH = "multiversaltale:earth";
    private static final String MOON = "multiversaltale:moon";
    /** Days of one real year, as the sheets give periods. */
    private static final double YEAR = 365.256;

    private final SkyModel sky;
    private final Map<String, Orbit> orbits;

    public Positions(SkyModel sky, Map<String, Orbit> orbits) {
        this.sky = sky;
        this.orbits = orbits;
    }

    /** Empty when a sheet on the way to the Sun does not say enough. */
    public Optional<Vec> of(String body, double day) {
        return of(body, day, orbits.size());
    }

    /**
     * Where a spot of open space is, beside a body on the sun's plane. The sun stands overhead there and never moves, so
     * up is always toward it.
     *
     * @param body km from the Sun
     * @param blocks from the body's middle
     */
    public static Vec beside(Vec body, Vec blocks, double kmPerBlock) {
        Vec toSun = Vec.ZERO.minus(body).times(1 / body.length());
        Vec side = new Vec(-toSun.z(), 0, toSun.x());
        Vec out = new Vec(0, 1, 0);
        Vec km = toSun.times(blocks.y()).plus(side.times(blocks.x())).plus(out.times(blocks.z()));
        return body.plus(km.times(kmPerBlock));
    }

    /** Less than 90 degrees from the Sun as seen from here; it says nothing about the horizon. */
    public static boolean byDay(Vec here, Vec body) {
        Vec toSun = Vec.ZERO.minus(here);
        Vec toBody = body.minus(here);
        // Rounding must not turn exactly 90 degrees into day.
        return toSun.dot(toBody) > 1e-9 * toSun.length() * toBody.length();
    }

    private Optional<Vec> of(String body, double day, int steps) {
        if (body.equals(SUN)) {
            return Optional.of(Vec.ZERO);
        }
        Orbit orbit = orbits.get(body);
        // Out of steps: the orbits go in a circle.
        if (orbit == null || steps == 0 || !(orbit.distance() instanceof Fact.Known<Double> distance)) {
            return Optional.empty();
        }
        return of(orbit.around(), day, steps - 1)
                .flatMap(middle -> turned(body, orbit, middle, day)
                        .map(angle -> middle.plus(onPath(orbit, angle, distance.value()))));
    }

    /** From the middle. The angle is what a circle would have turned; an oval is faster where it is near. */
    private static Vec onPath(Orbit orbit, double turned, double half) {
        double e = orbit.oval();
        double angle = turned;
        double out = half;
        if (e > 0 && orbit.closestPoint() instanceof Fact.Known<Double> degrees) {
            double closest = Math.toRadians(degrees.value());
            // Where an even clock stands on day 1, so that the body itself starts on the line at angle 0.
            double first = 2 * Math.atan(Math.sqrt((1 - e) / (1 + e)) * Math.tan(-closest / 2));
            double mean = Math.IEEEremainder(first - e * Math.sin(first) + turned, 2 * Math.PI);
            double eccentric = Math.copySign(Math.PI, mean);
            for (int i = 0; i < 30; i++) {
                eccentric -= (eccentric - e * Math.sin(eccentric) - mean) / (1 - e * Math.cos(eccentric));
            }
            double fromClosest = 2 * Math.atan(Math.sqrt((1 + e) / (1 - e)) * Math.tan(eccentric / 2));
            angle = closest + fromClosest;
            out = half * (1 - e * Math.cos(eccentric));
        }
        return new Vec(Math.cos(angle), 0, Math.sin(angle)).times(out);
    }

    /** How far round, in radians. */
    private Optional<Double> turned(String body, Orbit orbit, Vec middle, double day) {
        double turns;
        if (body.equals(EARTH)) {
            turns = sky.yearPart(day);
        } else if (body.equals(MOON)) {
            // The Moon's angle is measured from the Sun as seen from the Earth, so it starts at that direction.
            double toSun = Math.atan2(-middle.z(), -middle.x());
            return Optional.of(toSun + Math.toRadians(sky.moonAngle(day)));
        } else if (orbit.period() instanceof Fact.Known<Double> period) {
            // Planets keep their years in proportion to the game's; a moon keeps its real days.
            turns = orbit.around().equals(SUN) ? sky.years(day) * YEAR / period.value() : day / period.value();
        } else {
            return Optional.empty();
        }
        return Optional.of(2 * Math.PI * turns);
    }
}
