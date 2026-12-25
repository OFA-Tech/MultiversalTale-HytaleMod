package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.api.ZonesApi;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.sky.SkyList;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.ModIds;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Zone;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.ProgressSources;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.ZoneFiles;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The zones of this server, and which of them act on a player. */
@AutoService(ZonesApi.class)
public final class Zones implements ZonesApi {

    /** The same as for the travel message, so that walking along a border does not repeat a hint. */
    private static final Duration SAME_HINT = Duration.ofSeconds(5);

    private final Log log;
    private final Clock clock;
    private final ZoneFiles files;
    private final Places places;
    private final Dangers dangers;
    private final Translations translations;
    private final Messenger messenger;
    private final SkyWorlds worlds;
    private final SkyList<Zone> added;
    private final Failures failures = new Failures();

    /** What only shows while players are in a zone: why it does nothing, by zone id. Stale once the zone changed. */
    private final Map<String, Off> found = new ConcurrentHashMap<>();

    private final Set<String> logged = ConcurrentHashMap.newKeySet();
    private final Map<PlayerId, Set<String>> inside = new ConcurrentHashMap<>();
    private final Map<PlayerId, Map<String, Instant>> said = new ConcurrentHashMap<>();
    private volatile ProgressSources progress = (name, player) -> Optional.empty();
    private volatile boolean modsAdded;
    private volatile boolean failed;
    private volatile List<PlaceCatalog.Problem> unread = List.of();

    private record Off(Zone zone, String reason, Instant since) {}

    /** An answer copied from another mod is one turn late, which is nothing to write about. */
    private static final Duration LATE = Duration.ofSeconds(2);

    public Zones(
            Log log,
            Clock clock,
            ZoneFiles files,
            Places places,
            Dangers dangers,
            Translations translations,
            Messenger messenger,
            SkyWorlds worlds) {
        this.log = log;
        this.clock = clock;
        this.files = files;
        this.places = places;
        this.dangers = dangers;
        this.translations = translations;
        this.messenger = messenger;
        this.worlds = worlds;
        // Another mod can take its entry out of the shared table without us, and a zone hurts.
        added = new SkyList<>(Zone::id, log, clock, Duration.ofSeconds(1));
    }

    @Override
    public Subscription register(String modId, int priority, String zone) {
        ModIds.refuseOurs(modId);
        Zone read = files.zone(zone);
        Subscription entry = added.add(modId, priority, read);
        return () -> {
            entry.close();
            found.remove(read.id());
        };
    }

    void start(EntryTable<Zone> shared) {
        read();
        added.start(shared);
    }

    void sources(ProgressSources sources) {
        progress = sources;
    }

    void allModsStarted() {
        modsAdded = true;
        added.serverStarted();
        problems().stream()
                .map(problem -> problem.file() + " does nothing: " + problem.reason())
                .forEach(this::logOnce);
    }

    /** Reads the admins' files again and says what is wrong. */
    List<PlaceCatalog.Problem> reload() {
        read();
        logged.clear();
        // An admin asks, so the server runs, also if this mod was loaded after its start.
        allModsStarted();
        return problems();
    }

    private void read() {
        added.change(files.zones());
        unread = files.zoneProblems();
    }

    void stop() {
        added.stop();
        found.clear();
        inside.clear();
        said.clear();
        progress = (name, player) -> Optional.empty();
    }

    void forget(PlayerId player) {
        inside.remove(player);
        said.remove(player);
        failures.forget(player);
    }

    /** As if outside every zone, so that entering shows the hint again. */
    void left(PlayerId player) {
        inside.remove(player);
    }

    @Override
    public List<PlaceCatalog.Problem> problems() {
        List<PlaceCatalog.Problem> problems = new ArrayList<>(unread);
        problems.addAll(added.judge());
        if (!modsAdded) {
            return problems;
        }
        Set<String> known = dangers.all().stream().map(Danger::id).collect(Collectors.toSet());
        List<Zone> zones = added.all();
        found.values().removeIf(off -> !zones.contains(off.zone()));
        for (Zone zone : zones) {
            Off off = found.get(zone.id());
            String reason = !SkyEvent.MAIN_WORLD.equals(zone.place())
                            && places.get(zone.place()).isEmpty()
                    ? "there is no place " + zone.place()
                    : !known.contains(zone.danger())
                            ? "there is no danger " + zone.danger()
                            : off == null ? null : off.reason();
            if (reason != null) {
                problems.add(new PlaceCatalog.Problem("zone " + zone.id(), reason));
            }
        }
        return problems;
    }

    /**
     * How strong the zones make each danger for this player here, up to 1, and the hints of those just entered.
     *
     * @param counts whether a danger can do anything to this player here
     */
    Map<String, Double> at(PlayerId player, Spot spot, Supplier<Optional<String>> biome, Predicate<String> counts) {
        Map<String, Double> strengths = new HashMap<>();
        Set<String> now = new HashSet<>();
        Set<String> before = inside.getOrDefault(player, Set.of());
        List<Zone> zones;
        Set<String> here = new HashSet<>();
        try {
            zones = added.all();
            places.in(spot.world()).ifPresent(place -> here.add(place.id()));
            if (worlds.main().map(spot.world()::equals).orElse(false)) {
                here.add(SkyEvent.MAIN_WORLD);
            }
        } catch (Throwable e) {
            failures.report(log, "zones", "The zones cannot be read", e);
            return strengths;
        }
        Map<String, Optional<Boolean>> answers = new HashMap<>();
        Function<String, Optional<Boolean>> ask =
                name -> answers.computeIfAbsent(name, unused -> progress.reached(name, player));
        for (Zone zone : zones) {
            if (!here.contains(zone.place())) {
                continue;
            }
            try {
                if (isIn(zone, spot, biome) && counts.test(zone.danger()) && !reached(zone, ask)) {
                    now.add(zone.id());
                    strengths.merge(zone.danger(), zone.strength(), (one, two) -> Math.min(1, one + two));
                    if (!before.contains(zone.id())) {
                        hint(player, zone);
                    }
                }
                if (failed) {
                    failures.worked(zone.id() + " " + player.value());
                }
            } catch (Throwable e) {
                failed = true;
                failures.report(log, zone.id() + " " + player.value(), "The zone " + zone.id() + " failed", e);
            }
        }
        inside.put(player, now);
        return strengths;
    }

    private boolean isIn(Zone zone, Spot spot, Supplier<Optional<String>> biome) {
        if (zone.box().isPresent()) {
            return zone.box().get().contains(spot.x(), spot.y(), spot.z());
        }
        Optional<String> here = biome.get().filter(name -> !name.isBlank());
        if (here.isEmpty()) {
            off(zone, "Hytale tells no biome in this world, so a zone of biomes cannot act there; use from and to");
            return false;
        }
        on(zone);
        return zone.biomes().contains(here.get());
    }

    /** True also when nobody can answer: the zone could otherwise never be opened. */
    private boolean reached(Zone zone, Function<String, Optional<Boolean>> ask) {
        if (zone.until().isEmpty()) {
            return false;
        }
        Optional<Boolean> answer = ask.apply(zone.until().get());
        if (answer.isEmpty()) {
            Off before = found.get(zone.id());
            Instant since = before == null || !before.zone().equals(zone) ? clock.now() : before.since();
            String reason = "nobody answers whether " + zone.until().get() + " is reached";
            found.put(zone.id(), new Off(zone, reason, since));
            if (!clock.now().isBefore(since.plus(LATE))) {
                logOnce("zone " + zone.id() + " does nothing: " + reason);
            }
            return true;
        }
        on(zone);
        return answer.get();
    }

    private void on(Zone zone) {
        if (!found.isEmpty()) {
            found.remove(zone.id());
        }
    }

    private void off(Zone zone, String reason) {
        found.put(zone.id(), new Off(zone, reason, clock.now()));
        logOnce("zone " + zone.id() + " does nothing: " + reason);
    }

    private void hint(PlayerId player, Zone zone) {
        if (zone.hint().isEmpty()) {
            return;
        }
        Map<String, Instant> times = said.computeIfAbsent(player, unused -> new ConcurrentHashMap<>());
        Instant last = times.get(zone.id());
        if (last == null || !clock.now().isBefore(last.plus(SAME_HINT))) {
            times.put(zone.id(), clock.now());
            messenger.send(player, translations.text(player, zone.hint().get()));
        }
    }

    private void logOnce(String line) {
        if (logged.add(line)) {
            log.warn(line);
        }
    }
}
