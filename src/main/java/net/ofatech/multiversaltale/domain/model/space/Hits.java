package net.ofatech.multiversaltale.domain.model.space;

import java.util.List;
import java.util.Optional;
import java.util.function.DoubleFunction;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/** When a body will cover a station: worked out from the paths alone, with nothing loaded. */
public final class Hits {

    private Hits() {}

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
     * @param until no later start is looked for, and no later end is followed
     * @param step days between looks; short enough that no body passes a station between two
     */
    public static Optional<Hit> next(
            OpenSpace space, List<String> bodies, DoubleFunction<Vec> station, double from, double until, double step) {
        for (long i = 0; from + i * step <= until; i++) {
            double start = from + i * step;
            Optional<String> body = covering(space, bodies, station.apply(start), start);
            if (body.isPresent()) {
                double end = start;
                while (end < until
                        && covering(space, bodies, station.apply(end), end).isPresent()) {
                    end = Math.min(until, end + step);
                }
                return Optional.of(new Hit(body.get(), start, end));
            }
        }
        return Optional.empty();
    }

    private static Optional<String> covering(OpenSpace space, List<String> bodies, Vec spot, double day) {
        return bodies.stream()
                .filter(body -> space.at(body, day)
                        .filter(at -> at.minus(spot).length() < space.radius(body) + OpenSpace.STATION)
                        .isPresent())
                .findFirst();
    }
}
