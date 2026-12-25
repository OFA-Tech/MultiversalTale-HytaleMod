package net.ofatech.multiversaltale.domain.model.place;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Everything known about a world at this moment. A value nobody knows says why, and is never 0 for that.
 *
 * @param place id of the place it is, {@code multiversaltale:earth} for the main world; empty for any other world
 * @param time the world's own date and time; empty while the world is not open
 * @param daytime whether the sun gives light there, so it can burn
 * @param toSun the direction to the sun
 * @param circles id of what it goes around
 * @param moons ids of what goes around it
 */
public record WorldDetails(
        String world,
        Optional<String> place,
        Optional<LocalDateTime> time,
        Optional<Boolean> daytime,
        Optional<Vec> toSun,
        Optional<String> circles,
        List<String> moons,
        Fact<Double> gravity,
        Fact<Double> pressure,
        Fact<Map<String, Double>> air,
        Fact<Double> airDensity,
        Fact<Double> temperatureMin,
        Fact<Double> temperatureMax,
        Fact<Double> sunlight,
        Fact<Double> dayLength,
        Fact<Double> radiation) {}
