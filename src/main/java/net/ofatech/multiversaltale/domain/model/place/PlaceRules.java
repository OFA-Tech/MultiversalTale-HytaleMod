package net.ofatech.multiversaltale.domain.model.place;

import net.ofatech.sciencecore.domain.science.Constants;

/**
 * What a place changes in Hytale's own numbers.
 *
 * @param speedScale for the jump speed and for the landing speed that starts to hurt, always both
 * @param dayScale for the length of a day
 */
public record PlaceRules(double speedScale, double dayScale) {

    private static final double EARTH_GRAVITY = Constants.STANDARD_GRAVITY;

    /** The highest jump we allow, in blocks, and the speed that makes it. An admin may set a lower one. */
    public static final int MOST_BLOCKS = 20;

    private static final double MOST_SPEED = 3.03;

    public static PlaceRules of(Fact<Double> gravity, Fact<Double> dayLength, Realism realism) {
        return of(gravity, dayLength, realism, MOST_BLOCKS);
    }

    public static PlaceRules of(Fact<Double> gravity, Fact<Double> dayLength, Realism realism, int jumpCap) {
        double most = MOST_SPEED * Math.sqrt((double) jumpCap / MOST_BLOCKS);
        if (realism == Realism.OFF) {
            return new PlaceRules(1, 1);
        }
        // The pull itself is fixed in Hytale, so the jump starts faster: height grows with the speed squared.
        double speed = gravity instanceof Fact.Known<Double> known
                ? Math.min(Math.sqrt(EARTH_GRAVITY / known.value()), most)
                : 1;
        double days = dayLength instanceof Fact.Known<Double> known ? known.value() : 1;
        return new PlaceRules(speed, realism == Realism.REAL ? days : Math.sqrt(days));
    }
}
