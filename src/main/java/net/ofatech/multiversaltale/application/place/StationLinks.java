package net.ofatech.multiversaltale.application.place;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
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
        if (st.microPlanet() && st.lane().isPresent()) {
            // A micro-planet's spot is its lane position at the clock's day.
            spot = space.flatMap(found -> day.flatMap(
                    now -> found.laneDistance(st.lane().get()).flatMap(distance -> found.lanePosition(distance, now))));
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

    private List<LinkChoice> choices(Asked asked) {
        List<String> bodies = new ArrayList<>(asked.space().nearestFirst(asked.spot(), asked.day()).stream()
                .filter(body -> !asked.space().isStar(body))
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
                .flatMap(body -> asked.space().kmTo(area, asked.spot(), body, asked.day()).stream()
                        .map(km -> new LinkChoice(body, km)))
                .sorted(Comparator.comparingDouble(LinkChoice::km))
                .toList();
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
                        ? asked.space().stationSpot(body, asked.day())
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
        return stations.follow(actor, station, now -> {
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
            return Result.success(now.following(body, body.isEmpty() ? Optional.of(asked.spot()) : Optional.empty()));
        });
    }

    private static <T> Result<T> no(String code, String description) {
        return Result.failure(Error.conflict("Station." + code, description));
    }
}
