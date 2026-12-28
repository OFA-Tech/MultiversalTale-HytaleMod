package net.ofatech.multiversaltale.application.place;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.space.Hits;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.LinkChoice;
import net.ofatech.multiversaltale.domain.model.station.LinkPreview;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

/**
 * What a station follows: one of the bodies nearest it, or nothing, which leaves it still by the Sun. No block moves;
 * only where the station counts as being. Every call checks the right again.
 */
public final class StationLinks {

    /** How many bodies are offered, beside nothing and the one it follows now. */
    static final int LISTED = 5;

    /** Real seconds ahead that a preview looks for a hit; past a year of the Earth's. */
    static final double AHEAD = 14 * 86_400;

    private final Stations stations;
    private final SpaceAreas areas;
    private final StationHits hits;
    private final Places places;
    private final WorldClocks clocks;

    Executor background = ForkJoinPool.commonPool();

    public StationLinks(Stations stations, SpaceAreas areas, StationHits hits, Places places, WorldClocks clocks) {
        this.stations = stations;
        this.areas = areas;
        this.hits = hits;
        this.places = places;
        this.clocks = clocks;
    }

    /** A station, the space and the day it is asked about, and where the station is then. */
    private record Asked(Station station, OpenSpace space, double day, Vec spot) {}

    private Result<Asked> asked(PlayerId actor, String id) {
        Result<Station> station = stations.managed(actor, id);
        if (station.isFailure()) {
            return Result.failure(station.error());
        }
        Optional<OpenSpace> space = areas.space();
        Optional<Double> day = areas.day();
        Station st = station.value();
        Optional<Vec> spot;
        if (st.lane().isPresent()) {
            spot = space.flatMap(found -> day.flatMap(now -> SpaceAreas.inLane(found, st, now)));
        } else {
            spot = st.still().or(() -> space.flatMap(found -> day.flatMap(now -> found.stationSpot(st.link(), now))));
        }
        return space.isEmpty() || day.isEmpty() || spot.isEmpty()
                ? no("Unavailable", "Nobody knows where the bodies are")
                : Result.success(new Asked(station.value(), space.get(), day.get(), spot.get()));
    }

    /** Nearest first; nothing to follow is not listed, as it can always be chosen. */
    public Result<List<LinkChoice>> choices(PlayerId actor, String station) {
        Result<Asked> found = asked(actor, station);
        if (found.isFailure()) {
            return Result.failure(found.error());
        }
        return Result.success(choices(found.value()));
    }

    /** The other micro-planets and where each is in its lane: anyone's may be followed. */
    private Map<String, Vec> planets(Asked asked) {
        Map<String, Vec> found = new HashMap<>();
        for (Station station : stations.all()) {
            if (!station.id().equals(asked.station().id())) {
                stations.microPlanet(station.id())
                        .flatMap(planet -> SpaceAreas.inLane(asked.space(), planet, asked.day()))
                        .ifPresent(spot -> found.put(station.id(), spot));
            }
        }
        return found;
    }

    /** Blocks from the station to a body's surface, or to a micro-planet. */
    private static double away(Asked asked, Map<String, Vec> planets, String body) {
        Vec planet = planets.get(body);
        return planet != null
                ? asked.spot().minus(planet).length()
                : asked.spot()
                                .minus(asked.space().at(body, asked.day()).orElseThrow())
                                .length()
                        - asked.space().radius(body);
    }

    private List<LinkChoice> choices(Asked asked) {
        Map<String, Vec> planets = planets(asked);
        List<String> bodies = new ArrayList<>(Stream.concat(
                        asked.space().nearestFirst(asked.spot(), asked.day()).stream()
                                .filter(body -> !asked.space().isStar(body)),
                        planets.keySet().stream())
                .sorted(Comparator.comparingDouble(body -> away(asked, planets, body)))
                .limit(LISTED)
                .toList());
        String link = asked.station().link();
        if (!link.isEmpty() && !asked.space().isStar(link) && !bodies.contains(link)) {
            bodies.add(link);
        }
        String area = asked.station().still().isPresent()
                ? OpenSpace.DEEP
                : asked.space().scaleAround(link);
        return bodies.stream()
                .flatMap(body -> km(asked, area, planets, body).stream().map(km -> new LinkChoice(body, km)))
                .sorted(Comparator.comparingDouble(LinkChoice::km))
                .toList();
    }

    private static Optional<Double> km(Asked asked, String area, Map<String, Vec> planets, String body) {
        Vec planet = planets.get(body);
        if (planet == null) {
            return asked.space().kmTo(area, asked.spot(), body, asked.day());
        }
        return asked.space()
                .km(area, asked.spot(), asked.day())
                .flatMap(from -> asked.space()
                        .km(OpenSpace.DEEP, planet, asked.day())
                        .map(to -> to.minus(from).length()));
    }

    /** Where the station would count as being; a failure for a body that is not offered. */
    private Result<Vec> spotFor(Asked asked, String body) {
        if (body.isEmpty()) {
            return Result.success(asked.spot());
        }
        if (asked.space().isStar(body)) {
            return no("Star", "No station can follow a star");
        }
        Optional<Vec> spot =
                choices(asked).stream().anyMatch(choice -> choice.body().equals(body))
                        ? stations.microPlanet(body)
                                .map(planet -> SpaceAreas.inLane(asked.space(), planet, asked.day())
                                        .map(at -> at.plus(new Vec(OpenSpace.STATION, 0, 0))))
                                .orElseGet(() -> asked.space().stationSpot(body, asked.day()))
                        : Optional.empty();
        return spot.map(Result::success).orElseGet(() -> no("NotOffered", "That body is not offered"));
    }

    /**
     * What the station would have, worked out off the calling thread.
     *
     * @param body empty for nothing
     */
    public CompletableFuture<Result<LinkPreview>> preview(PlayerId actor, String station, String body) {
        Result<Asked> found = asked(actor, station);
        if (found.isFailure()) {
            return CompletableFuture.completedFuture(Result.failure(found.error()));
        }
        Asked asked = found.value();
        Result<Vec> spot = spotFor(asked, body);
        if (spot.isFailure()) {
            return CompletableFuture.completedFuture(Result.failure(spot.error()));
        }
        double sunlight = asked.space()
                .sunlight(body.isEmpty() ? OpenSpace.DEEP : asked.space().scaleAround(body), spot.value(), asked.day());
        double daySeconds = clocks.mainDaySeconds();
        return CompletableFuture.supplyAsync(
                () -> Result.success(new LinkPreview(
                        body,
                        sunlight,
                        warmth(sunlight),
                        body.isEmpty() ? nextHit(asked, daySeconds) : Optional.empty())),
                background);
    }

    /** A station that goes with a body is never covered, so only one that stays still is looked at. */
    private Optional<LinkPreview.NextHit> nextHit(Asked asked, double daySeconds) {
        if (!hits.closing()) {
            return Optional.empty();
        }
        return Hits.next(
                        asked.space(),
                        asked.space().canHit(Optional.empty()),
                        hits.microPlanets(asked.space()),
                        day -> asked.spot(),
                        asked.day(),
                        asked.day() + AHEAD / daySeconds,
                        StationHits.STEP)
                .map(hit -> {
                    double in = (hit.from() - asked.day()) * daySeconds;
                    return new LinkPreview.NextHit(hit.body(), in, in >= StationHits.WARNINGS[0]);
                });
    }

    private LinkPreview.Warmth warmth(double sunlight) {
        Starlight bands =
                places.get(Stations.OPEN_SPACE).map(PlaceSheet::starlight).orElseThrow();
        if (sunlight < bands.cold()) {
            return LinkPreview.Warmth.COLD;
        }
        return sunlight > bands.heat() ? LinkPreview.Warmth.HOT : LinkPreview.Warmth.MILD;
    }

    /**
     * Refused during a hit and in the day before an announced one.
     *
     * @param body empty for nothing
     */
    public Result<Station> follow(PlayerId actor, String station, String body) {
        Result<Asked> found = asked(actor, station);
        if (found.isFailure()) {
            return Result.failure(found.error());
        }
        Asked asked = found.value();
        if (asked.station().microPlanet()) {
            return no("MicroPlanet", "Undo the micro-planet first before changing its link");
        }
        Result<Vec> spot = spotFor(asked, body);
        if (spot.isFailure()) {
            return Result.failure(spot.error());
        }
        // From the id alone: an undo between a look and the lock must not turn it into a follow with no lane.
        boolean planet = station(body);
        return stations.follow(actor, station, now -> {
            Optional<Station> target = stations.microPlanet(body);
            if (planet && target.isEmpty()) {
                return no("NotOffered", "That body is not offered");
            }
            // What was asked about is what is changed: not if somebody else changed it meanwhile.
            if (!now.link().equals(asked.station().link())
                    || !now.still().equals(asked.station().still())) {
                return no("Busy", "It changed meanwhile");
            }
            if (now.microPlanet()) {
                return no("MicroPlanet", "Undo the micro-planet first before changing its link");
            }
            if (body.equals(now.link()) || body.isEmpty() && now.link().equals(Positions.SUN)) {
                return no("Already", "It follows that already");
            }
            if (hits.held(now)) {
                return no("Locked", "Not during a hit or in the day before one");
            }
            Station next = now.following(body, body.isEmpty() ? Optional.of(asked.spot()) : Optional.empty());
            // A follower keeps its micro-planet's lane, so it moves with it.
            return Result.success(next.withLane(
                    target.flatMap(Station::lane).orElse(null),
                    target.map(Station::laneKm).orElse(OptionalDouble.empty())));
        });
    }

    /** Whether a link names a station, a micro-planet, and not a sky body: theirs have a namespace. */
    static boolean station(String body) {
        return !body.isEmpty() && body.indexOf(':') < 0;
    }

    private static <T> Result<T> no(String code, String description) {
        return Result.failure(Error.conflict("Station." + code, description));
    }
}
