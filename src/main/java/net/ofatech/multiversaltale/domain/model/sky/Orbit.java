package net.ofatech.multiversaltale.domain.model.sky;

import net.ofatech.multiversaltale.domain.model.place.Fact;

/**
 * @param around id of the body in the middle
 * @param distance km
 * @param period Earth days for one turn
 * @param tilt degrees against the orbit of the body in the middle
 * @param facesParent always shows it the same side
 */
public record Orbit(
        String around, Fact<Double> distance, Fact<Double> period, Fact<Double> tilt, boolean facesParent) {}
