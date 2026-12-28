package net.ofatech.multiversaltale.application.place;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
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
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * Bodies covering the stations that stay still: the warnings, the closing and the reopening. A station that goes with a
 * body is never covered, by the design's rule.
 */
public final class StationHits {

    /** Real seconds before a hit at which its station is warned. */
    static final double[] WARNINGS = {86_400, 3_600, 600, 60};

    /** Days between looks; the fastest body moves less than a station's width in it. */
    static final double STEP = 0.005;

    /** Real seconds after which a look that failed is tried again. */
    static final double RETRY = 300;

    private final Stations stations;
    private final SpaceAreas areas;
    private final Places places;
    private final WorldClocks clocks;
    private final Players players;
    private final Messenger messenger;
    private final Translations translations;
    private final Log log;

    /** {@link Hits#next} for a station that stays still. */
    interface Search {
        Optional<Hits.Hit> next(OpenSpace space, Map<String, Double> lanes, Vec spot, double from, double until);
    }

    Executor background = ForkJoinPool.commonPool();
    Search search = (space, lanes, spot, from, until) ->
            Hits.next(space, space.canHit(Optional.empty()), lanes, day -> spot, from, until, STEP);

    private volatile BooleanSupplier on = () -> true;
    private final Map<String, Watch> watches = new ConcurrentHashMap<>();
    private double checked = Double.NaN;

    /** What is known of one still station. */
    private static final class Watch {
        private Vec spot;
        /** Until when each body's late pass has been told, so that a new look does not tell it again. */
        private final Map<String, Double> told = new HashMap<>();

        /** The micro-planets the last look was started with. */
        private Map<String, Double> lanes = Map.of();

        /** The hits that close it, soonest first. */
        private volatile List<Hits.Hit> announced = List.of();
        /** Found too late to warn of: the station stays open, and is only told. */
        private List<Hits.Hit> sudden = List.of();

        private double lookedAt;
        private double searched;
        private double retryAt = Double.NEGATIVE_INFINITY;
        private boolean failed;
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
            Translations translations,
            Log log) {
        this.stations = stations;
        this.areas = areas;
        this.places = places;
        this.clocks = clocks;
        this.players = players;
        this.messenger = messenger;
        this.translations = translations;
        this.log = log;
    }

    void use(BooleanSupplier closing) {
        on = closing;
    }

    boolean closing() {
        return on.getAsBoolean();
    }

    /**
     * Whether an announced hit runs or starts within a day, so that what it follows may not change. Takes no lock of
     * this: it is asked while the stations are locked, which {@link #check} takes after its own.
     */
    boolean held(Station station) {
        Optional<Double> now = day();
        return closing()
                && now.isPresent()
                && station.still()
                        .flatMap(spot -> stations.hitNotes(station.id())
                                .filter(notes -> notes.spot().equals(spot)))
                        .map(notes -> notes.announced().stream()
                                .anyMatch(
                                        hit -> now.get() < hit.to() && seconds(hit.from() - now.get()) <= WARNINGS[0]))
                        .orElse(false);
    }

    /** May be called from any world's thread every tick; it works once a second. */
    synchronized void check() {
        Optional<OpenSpace> space = areas.space();
        Optional<Double> day = day();
        if (space.isEmpty() || day.isEmpty()) {
            watches.clear();
            return;
        }
        double now = day.get();
        double second = 1 / clocks.mainDaySeconds();
        if (Math.abs(now - checked) < second) {
            return;
        }
        checked = now;
        stations.leaveStars(space.get(), now);
        if (!on.getAsBoolean()) {
            watches.clear();
            return;
        }
        List<Station> still = stations.all().stream()
                .filter(station -> station.still().isPresent())
                .toList();
        watches.keySet().retainAll(still.stream().map(Station::id).toList());
        Map<String, Double> lanes = microPlanets(space.get());
        still.forEach(station -> watch(space.get(), lanes, station, now));
    }

    /** Each micro-planet's id and km from the Sun: a copy, safe to look through on another thread. */
    Map<String, Double> microPlanets(OpenSpace space) {
        Map<String, Double> lanes = new HashMap<>();
        for (Station station : stations.all()) {
            if (station.microPlanet()) {
                OptionalDouble saved = station.laneKm();
                Optional<Double> km = saved.isPresent()
                        ? Optional.of(saved.getAsDouble())
                        : station.lane().flatMap(space::laneDistance);
                km.ifPresent(distance -> lanes.put(station.id(), distance));
            }
        }
        return Map.copyOf(lanes);
    }

    private void watch(OpenSpace space, Map<String, Double> lanes, Station station, double now) {
        Watch watch = watches.computeIfAbsent(station.id(), id -> new Watch());
        Vec spot = station.still().orElseThrow();
        if (!spot.equals(watch.spot)) {
            watch.spot = spot;
            watch.told.clear();
            watch.announced = stations.hitNotes(station.id())
                    .filter(notes -> notes.spot().equals(spot))
                    .map(HitNotes::announced)
                    .orElse(List.of());
            watch.sudden = List.of();
            watch.known = false;
        }
        // One made or undone changes what was found.
        if (!lanes.equals(watch.lanes)) {
            watch.lanes = lanes;
            watch.known = false;
        }
        double ahead = WARNINGS[0] / clocks.mainDaySeconds();
        double retry = RETRY / clocks.mainDaySeconds();
        // A clock set back ends the wait too.
        boolean waiting = now < watch.retryAt && now >= watch.retryAt - retry;
        boolean again = !watch.known || now < watch.lookedAt;
        if ((again || now + 1.5 * ahead > watch.searched) && !watch.looking && !waiting) {
            watch.looking = true;
            double from = again ? now : Math.max(watch.searched, now);
            double until = now + 2 * ahead;
            background.execute(() -> look(space, lanes, station.id(), watch, spot, again, now, from, until));
        }
        tell(station, watch, now);
    }

    private void look(
            OpenSpace space,
            Map<String, Double> lanes,
            String station,
            Watch watch,
            Vec spot,
            boolean again,
            double now,
            double from,
            double until) {
        List<Hits.Hit> found = new ArrayList<>();
        double searched = until;
        try {
            double start = from;
            while (start <= until) {
                Optional<Hits.Hit> next = search.next(space, lanes, spot, start, until);
                if (next.isEmpty()) {
                    break;
                }
                found.add(next.get());
                start = next.get().to() + STEP;
                searched = Math.max(searched, start);
            }
        } catch (RuntimeException e) {
            synchronized (this) {
                if (!watch.failed) {
                    log.error("The hits on station " + station + " could not be worked out; it is tried again", e);
                }
                watch.failed = true;
                watch.looking = false;
                watch.retryAt = now + RETRY / clocks.mainDaySeconds();
            }
            return;
        }
        synchronized (this) {
            watch.looking = false;
            watch.failed = false;
            // The station moved, or the micro-planets changed, while this ran.
            if (spot.equals(watch.spot) && lanes.equals(watch.lanes)) {
                Set<String> there = new HashSet<>(space.canHit(Optional.empty()));
                there.addAll(lanes.keySet());
                take(station, watch, there, found, again, now);
                watch.lookedAt = now;
                watch.searched = searched;
                watch.known = true;
            }
        }
    }

    /** A look from now replaces what was known; one further ahead adds to it. */
    private void take(String station, Watch watch, Set<String> there, List<Hits.Hit> found, boolean again, double now) {
        double ahead = WARNINGS[0] / clocks.mainDaySeconds();
        List<Hits.Hit> announced = new ArrayList<>(again ? List.of() : watch.announced);
        List<Hits.Hit> sudden = new ArrayList<>(again ? List.of() : watch.sudden);
        for (Hits.Hit hit : found) {
            Optional<Hits.Hit> before = watch.announced.stream()
                    .filter(old -> old.from() <= hit.to() + STEP && hit.from() <= old.to() + STEP)
                    .findFirst();
            if (before.isPresent()) {
                announced.remove(before.get());
                Hits.Hit old = before.get();
                // A hit found late joins an announced one without closing the station sooner than was said.
                boolean keep = there.contains(old.body()) && (hit.from() - now < ahead || old.from() <= hit.from());
                announced.add(keep ? new Hits.Hit(old.body(), old.from(), hit.to()) : hit);
            } else if (hit.from() - now >= ahead) {
                announced.add(hit);
            } else if (hit.from() > watch.told.getOrDefault(hit.body(), Double.NEGATIVE_INFINITY)) {
                sudden.add(hit);
            }
        }
        announced.removeIf(hit -> hit.to() <= now);
        announced.sort(Comparator.comparingDouble(Hits.Hit::from));
        watch.announced = List.copyOf(announced);
        watch.sudden = List.copyOf(sudden);
        Optional<HitNotes> saved = stations.hitNotes(station);
        if (saved.isPresent() || !announced.isEmpty()) {
            stations.note(
                    station,
                    new HitNotes(
                            watch.spot,
                            watch.announced,
                            saved.map(HitNotes::passed).orElse("")));
        }
    }

    private void tell(Station station, Watch watch, double now) {
        List<Hits.Hit> started =
                watch.sudden.stream().filter(hit -> now >= hit.from()).toList();
        if (!started.isEmpty()) {
            watch.sudden =
                    watch.sudden.stream().filter(hit -> !started.contains(hit)).toList();
            started.forEach(hit -> watch.told.put(hit.body(), hit.to()));
            passed(station, watch, started.getFirst().body());
        }
        Optional<Hits.Hit> coming =
                watch.announced.stream().filter(hit -> now < hit.to()).findFirst();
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

    /** Kept for an owner who is away, to be told when they join. */
    private void passed(Station station, Watch watch, String body) {
        toAll(station, player -> line(player, "passed", station, body, 0));
        if (players.find(station.owner()).isEmpty()) {
            stations.note(station.id(), new HitNotes(watch.spot, watch.announced, body));
        }
    }

    /** The hit that closes this station now. */
    synchronized Optional<Hits.Hit> covering(Station station) {
        Watch watch = watches.get(station.id());
        return watch == null
                ? Optional.empty()
                : day().flatMap(now -> watch.announced.stream()
                        .filter(hit -> now >= hit.from() && now < hit.to())
                        .findFirst());
    }

    /** The closed station this spot belongs to. */
    Optional<Station> closedAt(Spot spot) {
        if (watches.values().stream().noneMatch(watch -> !watch.announced.isEmpty())) {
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

    /** What to say about this station's next or present hit; empty if none closes it within a day. */
    synchronized Optional<String> notice(PlayerId viewer, Station station) {
        Watch watch = watches.get(station.id());
        Optional<Double> day = day();
        if (watch == null || day.isEmpty()) {
            return Optional.empty();
        }
        double now = day.get();
        return watch.announced.stream()
                .filter(hit -> now < hit.to())
                .findFirst()
                .filter(hit -> seconds(hit.from() - now) <= WARNINGS[0])
                .map(hit -> now >= hit.from()
                        ? line(viewer, "closed", station, hit.body(), seconds(hit.to() - now))
                        : line(viewer, "warn", station, hit.body(), seconds(hit.from() - now)));
    }

    /** What a player is told on joining, about every station of theirs. */
    synchronized void joined(PlayerId player) {
        stations.all().stream().filter(station -> station.has(player)).forEach(station -> {
            stations.hitNotes(station.id())
                    .filter(notes ->
                            station.owner().equals(player) && !notes.passed().isEmpty())
                    .ifPresent(notes -> {
                        messenger.send(player, line(player, "passed", station, notes.passed(), 0));
                        stations.note(station.id(), new HitNotes(notes.spot(), notes.announced(), ""));
                    });
            notice(player, station).ifPresent(text -> messenger.send(player, text));
        });
    }

    /** The body beside which a player moved out of this closed station lands.
     * A planet or moon hit keeps its own body. A micro-planet hit lands beside the nearest body a player can
     * arrive beside, measured from the station's place in open space, or beside the Moon when none qualifies
     * or the station's place or the sky is not known. "Nearest" is taken at the moment the station closes. */
    String movedOutBody(Station station, Hits.Hit hit) {
        if (stations.microPlanet(hit.body()).isEmpty()) {
            return hit.body();
        }
        return station.still()
                .flatMap(spot -> areas.space().flatMap(space -> space.nearestArrivable(spot, hit.from())))
                .orElse(OpenSpace.HOME);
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
        return stations.all().stream()
                .filter(station -> station.id().equals(body))
                .map(Station::name)
                .findFirst()
                .or(() -> places.get(body).map(sheet -> translations.text(player, sheet.name())))
                .orElseGet(() -> body.substring(body.indexOf(':') + 1));
    }

    private double seconds(double days) {
        return days * clocks.mainDaySeconds();
    }

    private Optional<Double> day() {
        return clocks.mainTime().map(SkyModel::days);
    }
}
