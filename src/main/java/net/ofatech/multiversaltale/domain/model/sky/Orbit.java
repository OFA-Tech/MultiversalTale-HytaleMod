package net.ofatech.multiversaltale.domain.model.sky;

import net.ofatech.multiversaltale.domain.model.place.Fact;

/**
 * @param around id of the body in the middle
 * @param distance km
 * @param period Earth days for one turn
 * @param tilt degrees against the orbit of the body in the middle
 * @param facesParent always shows it the same side
 * @param eccentricity how oval the path is; unknown is a circle. {@code distance} is then half its length
 * @param closestPoint degrees round from the line all bodies start on to where it is nearest
 */
public record Orbit(
        String around,
        Fact<Double> distance,
        Fact<Double> period,
        Fact<Double> tilt,
        boolean facesParent,
        Fact<Double> eccentricity,
        Fact<Double> closestPoint) {

    public Orbit(String around, Fact<Double> distance, Fact<Double> period, Fact<Double> tilt, boolean facesParent) {
        this(around, distance, period, tilt, facesParent, new Fact.Unknown<>("round"), new Fact.Unknown<>("round"));
    }

    public double oval() {
        return eccentricity instanceof Fact.Known<Double> known ? known.value() : 0;
    }
}
