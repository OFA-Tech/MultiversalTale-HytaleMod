package net.ofatech.multiversaltale.application.place;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.function.BooleanSupplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.space.Hits;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;

/**
 * Bodies covering the stations that stay still: the warnings, the closing and the reopening. A station that goes with a
 * body is never covered, by the design's rule.
 */
public final class StationHits {

    /** Real seconds before a hit at which its station is warned. */
    static final double[] WARNINGS = {86_400, 3_600, 600, 60};

    /** Days between looks; the fastest body moves less than a station's width in it. */
    private static final double STEP = 0.005;

    private final Stations stations;
    private final SpaceAreas areas;
    private final Places places;
    private final WorldClocks clocks;
    private final Players players;
    private final Messenger messenger;
    private final Translations translations;

    Executor background = ForkJoinPool.commonPool();
    private volatile BooleanSupplier on = () -> true;
    private final Map<String, Watch> watches = new ConcurrentHashMap<>();
    private double checked = Double.NaN;

    /** What is known of one still station. */
    private static final class Watch {
        private Vec spot;
        private volatile Optional<Hits.Hit> hit = Optional.empty();
        private double lookedAt;
        private boolean looking;
        private boolean known;
        private boolean closed;
        private double warned = Double.POSITIVE_INFINITY;
    }

    public StationHits(
            Stations stations,
            SpaceAreas areas,
            Places places,
            WorldClocks clocks,
            Players players,
            Messenger messenger,
            Translations translations) {
        this.stations = stations;
        this.areas = areas;
        this.places = places;
        this.clocks = clocks;
        this.players = players;
        this.messenger = messenger;
        this.translations = translations;
    }

    void use(BooleanSupplier closing) {
        on = closing;
    }

    /** May be called from any world's thread every tick; it works once a second. */
    synchronized void check() {
        Optional<OpenSpace> space = areas.space();
        Optional<Double> day = day();
        if (!on.getAsBoolean() || space.isEmpty() || day.isEmpty()) {
            watches.clear();
            return;
        }
        double now = day.get();
        double second = 1 / clocks.mainDaySeconds();
        if (Math.abs(now - checked) < second) {
            return;
        }
        checked = now;
        List<Station> still = stations.all().stream()
                .filter(station -> station.still().isPresent())
                .toList();
        watches.keySet().retainAll(still.stream().map(Station::id).toList());
        still.forEach(station -> watch(space.get(), station, now));
    }

    private void watch(OpenSpace space, Station station, double now) {
        Watch watch = watches.computeIfAbsent(station.id(), id -> new Watch());
        Vec spot = station.still().orElseThrow();
        double ahead = WARNINGS[0] / clocks.mainDaySeconds();
        if (!spot.equals(watch.spot)) {
            watch.spot = spot;
            watch.known = false;
        }
        boolean stale = !watch.known
                || now < watch.lookedAt
                || watch.hit.map(hit -> now >= hit.to()).orElse(now > watch.lookedAt + ahead);
        if (stale && !watch.looking) {
            watch.looking = true;
            background.execute(() -> look(space, watch, spot, now, now + 2 * ahead));
        }
        if (watch.known) {
            tell(station, watch, now);
        }
    }

    private void look(OpenSpace space, Watch watch, Vec spot, double now, double until) {
        Optional<Hits.Hit> found = Hits.next(space, space.canHit(Optional.empty()), day -> spot, now, until, STEP);
        synchronized (this) {
            watch.hit = found;
            watch.lookedAt = now;
            watch.looking = false;
            watch.known = true;
        }
    }

    private void tell(Station station, Watch watch, double now) {
        Optional<Hits.Hit> coming = watch.hit.filter(hit -> now < hit.to());
        boolean covered = coming.map(hit -> now >= hit.from()).orElse(false);
        if (watch.closed && !covered) {
            watch.closed = false;
            watch.warned = Double.POSITIVE_INFINITY;
            toAll(station, player -> line(player, "open", station, "", 0));
        }
        if (coming.isEmpty()) {
            return;
        }
        Hits.Hit hit = coming.get();
        if (covered) {
            if (!watch.closed) {
                watch.closed = true;
                toAll(station, player -> line(player, "closed", station, hit.body(), seconds(hit.to() - now)));
            }
            return;
        }
        double left = seconds(hit.from() - now);
        for (int i = WARNINGS.length - 1; i >= 0; i--) {
            if (left <= WARNINGS[i]) {
                if (WARNINGS[i] < watch.warned) {
                    watch.warned = WARNINGS[i];
                    toAll(station, player -> line(player, "warn", station, hit.body(), left));
                }
                return;
            }
        }
        // Further off than the first warning: a later hit, or the date was set back.
        watch.warned = Double.POSITIVE_INFINITY;
    }

    /** The hit that covers this station now. */
    synchronized Optional<Hits.Hit> covering(Station station) {
        Watch watch = watches.get(station.id());
        return watch == null
                ? Optional.empty()
                : day().flatMap(now -> watch.hit.filter(hit -> now >= hit.from() && now < hit.to()));
    }

    /** The closed station this spot belongs to. */
    Optional<Station> closedAt(Spot spot) {
        if (watches.values().stream().noneMatch(watch -> watch.hit.isPresent())) {
            return Optional.empty();
        }
        return stations.at(spot).filter(station -> covering(station).isPresent());
    }

    /** Real seconds until the station with this spot opens again. */
    OptionalDouble closedFor(Spot spot) {
        Optional<Double> now = day();
        return closedAt(spot)
                .flatMap(this::covering)
                .map(hit -> OptionalDouble.of(seconds(hit.to() - now.orElseThrow())))
                .orElse(OptionalDouble.empty());
    }

    /** What to say about this station's next or present hit; empty if none is within a day. */
    synchronized Optional<String> notice(PlayerId viewer, Station station) {
        Watch watch = watches.get(station.id());
        Optional<Double> day = day();
        if (watch == null || day.isEmpty()) {
            return Optional.empty();
        }
        double now = day.get();
        return watch.hit
                .filter(hit -> now < hit.to() && seconds(hit.from() - now) <= WARNINGS[0])
                .map(hit -> now >= hit.from()
                        ? line(viewer, "closed", station, hit.body(), seconds(hit.to() - now))
                        : line(viewer, "warn", station, hit.body(), seconds(hit.from() - now)));
    }

    /** What a player is told on joining, about every station of theirs. */
    void joined(PlayerId player) {
        stations.all().stream()
                .filter(station -> station.has(player))
                .forEach(station -> notice(player, station).ifPresent(text -> messenger.send(player, text)));
    }

    /** What a player is told who is moved out of a closed station. */
    void movedOut(PlayerId player, Station station) {
        covering(station)
                .ifPresent(hit -> messenger.send(
                        player, line(player, "moved", station, hit.body(), seconds(hit.to() - day().orElseThrow()))));
    }

    private void toAll(Station station, java.util.function.Function<PlayerId, String> text) {
        players.online().stream()
                .filter(player -> station.has(player.id()))
                .forEach(player -> messenger.send(player.id(), text.apply(player.id())));
    }

    private String line(PlayerId player, String key, Station station, String body, double left) {
        return translations
                .text(player, "multiversaltale.station.hit." + key)
                .replace("{station}", station.name())
                .replace("{body}", body.isEmpty() ? "" : name(player, body))
                .replace(
                        "{time}", left < 3_600 ? (int) Math.ceil(left / 60) + " min" : Math.round(left / 3_600) + " h");
    }

    private String name(PlayerId player, String body) {
        return places.get(body)
                .map(sheet -> translations.text(player, sheet.name()))
                .orElseGet(() -> body.substring(body.indexOf(':') + 1));
    }

    private double seconds(double days) {
        return days * clocks.mainDaySeconds();
    }

    private Optional<Double> day() {
        return clocks.mainTime().map(SkyModel::days);
    }
}
