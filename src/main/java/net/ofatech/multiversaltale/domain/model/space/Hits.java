package net.ofatech.multiversaltale.domain.model.space;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.DoubleFunction;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/** When a body will cover a station: worked out from the paths alone, with nothing loaded. */
public final class Hits {

    private Hits() {}

    /** Days after which a station that never gets free, inside the Sun, is no longer followed. */
    private static final double LONGEST = 1_000;

    /**
     * @param body the first to cover it
     * @param from day it is first covered
     * @param to day it is free again, of every body
     */
    public record Hit(String body, double from, double to) {}

    /**
     * The first time a station is covered. A time already running at {@code from} counts from there.
     *
     * @param bodies those that can hit it
     * @param station its logical spot on a day
     * @param until no later start is looked for; the end of a hit is followed past it
     * @param step days between looks; short enough that no body passes a station between two
     */
    public static Optional<Hit> next(
            OpenSpace space, List<String> bodies, DoubleFunction<Vec> station, double from, double until, double step) {
        return next(space, bodies, Map.of(), station, from, until, step);
    }

    /** @param lanes micro-planets that can hit it too: each one's id and km from the Sun */
    public static Optional<Hit> next(
            OpenSpace space,
            List<String> bodies,
            Map<String, Double> lanes,
            DoubleFunction<Vec> station,
            double from,
            double until,
            double step) {
        for (long i = 0; from + i * step <= until; i++) {
            double start = from + i * step;
            Optional<String> body = covering(space, bodies, lanes, station.apply(start), start);
            if (body.isPresent()) {
                double end = start;
                while (end < start + LONGEST
                        && covering(space, bodies, lanes, station.apply(end), end)
                                .isPresent()) {
                    end += step;
                }
                return Optional.of(new Hit(body.get(), start, end));
            }
        }
        return Optional.empty();
    }

    private static Optional<String> covering(
            OpenSpace space, List<String> bodies, Map<String, Double> lanes, Vec spot, double day) {
        Optional<String> hit = bodies.stream()
                .filter(body -> space.at(body, day)
                        .filter(at -> at.minus(spot).length() < space.radius(body) + OpenSpace.STATION)
                        .isPresent())
                .findFirst();
        // A micro-planet has no ball of its own: only the station's size.
        return hit.or(() -> lanes.entrySet().stream()
                .filter(lane -> space.laneSpot(Optional.empty(), OptionalDouble.of(lane.getValue()), day)
                        .filter(at -> at.minus(spot).length() < OpenSpace.STATION)
                        .isPresent())
                .map(Map.Entry::getKey)
                .findFirst());
    }
}
