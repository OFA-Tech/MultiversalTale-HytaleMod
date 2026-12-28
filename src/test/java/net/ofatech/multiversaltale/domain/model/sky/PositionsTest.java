package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import org.junit.jupiter.api.Test;

class PositionsTest {

    private static final String SUN = "multiversaltale:sun";
    private static final String EARTH = "multiversaltale:earth";
    private static final String MOON = "multiversaltale:moon";
    private static final String MARS = "multiversaltale:mars";
    private static final String PHOBOS = "multiversaltale:phobos";

    private final Map<String, Orbit> orbits = new HashMap<>(Map.of(
            EARTH, orbit(SUN, 1000, 365.256),
            MOON, orbit(EARTH, 10, 27.3),
            MARS, orbit(SUN, 1500, 2 * 365.256),
            PHOBOS, orbit(MARS, 2, 4)));

    private static Orbit orbit(String around, double distance, double period) {
        return new Orbit(around, known(distance), known(period), known(0.0), false);
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    private static SkyModel model(OptionalInt shortYear) {
        return new SkyModel(new SkyRules(Month.TWENTY_NINE, true, shortYear, EclipseRate.REAL), Optional.empty());
    }

    private Positions positions(OptionalInt shortYear) {
        return new Positions(model(shortYear), orbits);
    }

    private static double degrees(Vec from, Vec to) {
        Vec way = to.minus(from);
        return (Math.toDegrees(Math.atan2(way.z(), way.x())) + 360) % 360;
    }

    @Test
    void everythingStartsAtOneAngleAndASameDayGivesTheSamePlace() {
        Positions at = positions(OptionalInt.empty());

        assertThat(at.of(EARTH, 0)).contains(new Vec(1000, 0, 0));
        assertThat(at.of(MARS, 0)).contains(new Vec(1500, 0, 0));
        assertThat(at.of(PHOBOS, 0)).contains(new Vec(1502, 0, 0));
        assertThat(at.of(SUN, 123)).contains(Vec.ZERO);
        assertThat(at.of(MARS, 77.5)).isEqualTo(positions(OptionalInt.empty()).of(MARS, 77.5));
    }

    @Test
    void anOvalPathStartsOnTheSameLineAndGoesNearestWhereItsSheetSays() {
        orbits.put(MARS, new Orbit(SUN, known(1500), known(2 * 365.256), known(0.0), false, known(0.2), known(90)));
        Positions at = positions(OptionalInt.of(40));

        assertThat(degrees(Vec.ZERO, at.of(MARS, 0).orElseThrow()) % 360).isCloseTo(0, within(1e-6));
        assertThat(at.of(MARS, 80)
                        .orElseThrow()
                        .minus(at.of(MARS, 0).orElseThrow())
                        .length())
                .isLessThan(1e-6);
        Vec nearest = at.of(MARS, 0).orElseThrow();
        Vec farthest = nearest;
        for (double day = 0; day < 80; day += 0.01) {
            Vec spot = at.of(MARS, day).orElseThrow();
            nearest = spot.length() < nearest.length() ? spot : nearest;
            farthest = spot.length() > farthest.length() ? spot : farthest;
        }
        assertThat(nearest.length()).isCloseTo(1200, within(0.01));
        assertThat(farthest.length()).isCloseTo(1800, within(0.01));
        assertThat(degrees(Vec.ZERO, nearest)).isCloseTo(90, within(0.5));
        assertThat(degrees(Vec.ZERO, farthest)).isCloseTo(270, within(0.5));
    }

    /** Our own Kepler solver as it was before ScienceCore did it; no body may move. */
    @Test
    void ovalPathsAreWhereTheyWereBeforeScienceCore() {
        Positions at = positions(OptionalInt.of(40));
        double worst = 0;
        for (double e : new double[] {0, 0.0167, 0.2056, 0.252, 0.89}) {
            for (double closest : new double[] {0, 75, 180, 336.04}) {
                orbits.put(
                        MARS, new Orbit(SUN, known(6e9), known(730.512), known(0.0), false, known(e), known(closest)));
                for (double day : new double[] {0, 1, 13.25, 79.9, 1_000_000}) {
                    double turned = 2 * Math.PI * (model(OptionalInt.of(40)).years(day) * 365.256 / 730.512);
                    Vec now = at.of(MARS, day).orElseThrow();
                    worst = Math.max(
                            worst, now.minus(old(6e9, e, closest, turned)).length());
                }
            }
        }
        assertThat(worst).isLessThan(0.01);
    }

    private static Vec old(double half, double e, double degrees, double turned) {
        double angle = turned;
        double out = half;
        if (e > 0) {
            double closest = Math.toRadians(degrees);
            double first = 2 * Math.atan(Math.sqrt((1 - e) / (1 + e)) * Math.tan(-closest / 2));
            double mean = Math.IEEEremainder(first - e * Math.sin(first) + turned, 2 * Math.PI);
            double eccentric = Math.copySign(Math.PI, mean);
            for (int i = 0; i < 30; i++) {
                eccentric -= (eccentric - e * Math.sin(eccentric) - mean) / (1 - e * Math.cos(eccentric));
            }
            angle = closest + 2 * Math.atan(Math.sqrt((1 + e) / (1 - e)) * Math.tan(eccentric / 2));
            out = half * (1 - e * Math.cos(eccentric));
        }
        return new Vec(Math.cos(angle), 0, Math.sin(angle)).times(out);
    }

    @Test
    void oneFullPeriodComesBackToTheStart() {
        Positions at = positions(OptionalInt.of(40));

        assertThat(at.of(EARTH, 40).orElseThrow().minus(new Vec(1000, 0, 0)).length())
                .isLessThan(1e-6);
        // Mars takes two of Earth's years, so two of the short ones.
        assertThat(at.of(MARS, 80).orElseThrow().minus(new Vec(1500, 0, 0)).length())
                .isLessThan(1e-6);
        assertThat(degrees(Vec.ZERO, at.of(MARS, 40).orElseThrow())).isCloseTo(180, within(1e-6));
    }

    @Test
    void theEarthAgreesWithTheSeasonsInAShortAndACalendarYear() {
        for (OptionalInt year : new OptionalInt[] {OptionalInt.of(40), OptionalInt.empty()}) {
            for (double day : new double[] {1, 13.25, 200, 500.5}) {
                assertThat(degrees(Vec.ZERO, positions(year).of(EARTH, day).orElseThrow()))
                        .isCloseTo(360 * model(year).yearPart(day), within(1e-6));
            }
        }
    }

    @Test
    void theMoonStandsBetweenSunAndEarthAtNewMoonAndBehindTheEarthAtFullMoon() {
        SkyModel model = model(OptionalInt.empty());
        Positions at = positions(OptionalInt.empty());
        for (double start : new double[] {0, 95, 190, 281}) {
            for (double want : new double[] {0, 180}) {
                double day = start;
                while (Math.abs(model.moonAngle(day) - want) > 0.05) {
                    day += 0.001;
                }
                Vec earth = at.of(EARTH, day).orElseThrow();
                Vec moon = at.of(MOON, day).orElseThrow();
                double turned = (degrees(earth, moon) - degrees(earth, Vec.ZERO) + 360) % 360;
                assertThat(Math.min(Math.abs(turned - want), 360 - Math.abs(turned - want)))
                        .isLessThan(0.1);
                assertThat(moon.minus(earth).length()).isCloseTo(10, within(1e-6));
                // Seen from the Earth, the new Moon is nearer the Sun than the Earth is, the full Moon farther.
                assertThat(moon.length()).isCloseTo(want == 0 ? 990 : 1010, within(1e-3));
            }
        }
    }

    @Test
    void aMoonMovesWithItsPlanetAndKeepsItsRealPeriod() {
        Positions at = positions(OptionalInt.of(40));
        for (double day : new double[] {1, 2, 5, 33}) {
            Vec mars = at.of(MARS, day).orElseThrow();
            Vec phobos = at.of(PHOBOS, day).orElseThrow();

            assertThat(phobos.minus(mars).length()).isCloseTo(2, within(1e-9));
            assertThat(degrees(mars, phobos)).isCloseTo(360 * day / 4 % 360, within(1e-6));
        }
    }

    @Test
    void whatASheetDoesNotSayLeavesItAndAllThatCirclesItUnknown() {
        orbits.put(MARS, new Orbit(SUN, known(1500), new Fact.Unknown<>("?"), known(0.0), false));

        assertThat(positions(OptionalInt.empty()).of(MARS, 5)).isEmpty();
        assertThat(positions(OptionalInt.empty()).of(PHOBOS, 5)).isEmpty();
        assertThat(positions(OptionalInt.empty()).of("other:rock", 5)).isEmpty();

        // Orbits in a circle end too.
        orbits.put("a:one", orbit("a:two", 1, 1));
        orbits.put("a:two", orbit("a:one", 1, 1));
        assertThatCode(() -> assertThat(positions(OptionalInt.empty()).of("a:one", 5))
                        .isEmpty())
                .doesNotThrowAnyException();
    }

    @Test
    void aBodyIsSeenByDayBelowNinetyDegreesFromTheSun() {
        Vec here = new Vec(1000, 0, 0);

        assertThat(Positions.byDay(here, at(here, 89))).isTrue();
        assertThat(Positions.byDay(here, at(here, 90))).isFalse();
        assertThat(Positions.byDay(here, at(here, 91))).isFalse();
    }

    /** A point seen this many degrees away from the Sun, which is at the middle. */
    private static Vec at(Vec here, double degrees) {
        double angle = Math.toRadians(180 - degrees);
        return here.plus(new Vec(10 * Math.cos(angle), 0, 10 * Math.sin(angle)));
    }
}
