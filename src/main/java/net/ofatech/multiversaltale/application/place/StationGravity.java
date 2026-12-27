package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.api.StationsApi.Gravity;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.room.AirSearch;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.event.StationClosed;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.GravityBlocks;
import net.ofatech.multiversaltale.domain.ports.game.GravityPower;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

@AutoService(FeatureModule.class)
public final class StationGravity implements FeatureModule, GravityBlocks.Rules, GravityPower.Consumer {
    private static final int WATTS = 100;
    // TechnicalCore hands out the power tick by tick, so uneven ticks leave a full second a few joules short.
    private static final int ENOUGH = 90;
    private static final int GRACE_MILLIS = 1500;
    private static final int TOP = 121;
    private static final int HEIGHT = 32;

    private record Chunk(int x, int z) {
        static Chunk at(Spot spot) {
            return new Chunk(
                    Math.floorDiv((int) Math.floor(spot.x()), 32), Math.floorDiv((int) Math.floor(spot.z()), 32));
        }
    }

    private record Generator(boolean on, Instant asked, Instant until) {
        static Generator switched(boolean on) {
            return new Generator(on, null, null);
        }
    }

    private final Stations stations;
    private final StationHits hits;
    private final Rooms rooms;
    private final DriftModule drift;
    private final GravityBlocks blocks;
    private final Clock clock;
    private final Translations texts;
    private final Map<Spot, Generator> loaded = new ConcurrentHashMap<>();
    private final Map<String, Map<Chunk, String>> coverage = new ConcurrentHashMap<>();
    private final Map<String, Map<Chunk, String>> footprints = new ConcurrentHashMap<>();
    private volatile boolean installed;
    private volatile boolean linked;
    private Subscription closed = () -> {};
    private Runnable unlink = () -> {};

    public StationGravity(
            Stations stations,
            StationHits hits,
            Rooms rooms,
            DriftModule drift,
            GravityBlocks blocks,
            Clock clock,
            Translations texts) {
        this.stations = stations;
        this.hits = hits;
        this.rooms = rooms;
        this.drift = drift;
        this.blocks = blocks;
        this.clock = clock;
        this.texts = texts;
    }

    @Override
    public void setup(ModuleContext context) {
        blocks.connect(this);
        closed = context.events().subscribe(StationClosed.class, event -> {
            removeStation(coverage, event.station());
            footprints.values().forEach(chunks -> chunks.values().removeIf(event.station()::equals));
        });
    }

    private static void removeStation(Map<String, Map<Chunk, String>> index, String station) {
        index.replaceAll((world, chunks) -> {
            Map<Chunk, String> kept = new HashMap<>(chunks);
            kept.values().removeIf(station::equals);
            return Map.copyOf(kept);
        });
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(GravityPower.class).ifPresent(power -> unlink = power.connect(this));
        rooms.stationCoverage(this::covering, this::footprint);
        drift.stationWeight((player, spot) -> {
            rooms.stationFeet(player, spot);
            return weight(spot);
        });
    }

    @Override
    public void shutdown() {
        closed.close();
        unlink.run();
        coverage.clear();
        footprints.clear();
        loaded.clear();
    }

    @Override
    public boolean mayPlace(Spot block) {
        return station(block) != null;
    }

    private Station station(Spot block) {
        return inHeight(block) ? stations.at(block).orElse(null) : null;
    }

    private boolean eligible(Station station) {
        return station != null && (hits == null || hits.covering(station).isEmpty());
    }

    private static boolean inHeight(Spot spot) {
        return spot.y() >= TOP - HEIGHT && spot.y() < TOP + HEIGHT;
    }

    @Override
    public void load(Spot block, boolean on) {
        loaded.put(block, Generator.switched(on));
        tick(block.world());
    }

    @Override
    public void unload(Spot block) {
        loaded.remove(block);
        tick(block.world());
    }

    @Override
    public void worldClosed(String world) {
        footprints.remove(world);
        coverage.remove(world);
        loaded.keySet().removeIf(block -> block.world().equals(world));
    }

    @Override
    public void tick(String world) {
        Map<Chunk, String> chunks = new HashMap<>();

        Instant now = clock.now();
        for (var entry : loaded.entrySet()) {
            Spot block = entry.getKey();
            if (!block.world().equals(world)) {
                continue;
            }
            Station station = station(block);
            boolean eligible = eligible(station);
            if (!eligible) {
                loaded.computeIfPresent(block, (at, old) -> Generator.switched(old.on()));
            }
            if (station != null) {
                var known = footprints.computeIfAbsent(world, name -> new ConcurrentHashMap<>());
                Chunk middle = Chunk.at(Stations.middle(world, station.spot()));
                boolean running = eligible && running(entry.getValue(), now);
                for (int x = middle.x() - 1; x <= middle.x() + 1; x++) {
                    for (int z = middle.z() - 1; z <= middle.z() + 1; z++) {
                        Chunk chunk = new Chunk(x, z);
                        known.put(chunk, station.id());
                        if (running) {
                            chunks.put(chunk, station.id());
                        }
                    }
                }
            }
        }
        if (chunks.isEmpty()) {
            coverage.remove(world);
        } else {
            coverage.put(world, Map.copyOf(chunks));
        }
    }

    String covering(Spot feet) {
        return inHeight(feet) ? coverage.getOrDefault(feet.world(), Map.of()).get(Chunk.at(feet)) : null;
    }

    private String footprint(Spot feet) {
        return inHeight(feet) ? footprints.getOrDefault(feet.world(), Map.of()).get(Chunk.at(feet)) : null;
    }

    boolean weight(Spot feet) {
        String id = covering(feet);
        return id != null
                && rooms.closedSpace(feet, id)
                        .filter(end -> end == AirSearch.End.CLOSED)
                        .isPresent();
    }

    Map<Spot, Gravity> status(String station) {
        Map<Spot, Gravity> status = new HashMap<>();
        loaded.forEach((block, generator) -> {
            Station found = station(block);
            if (found != null && found.id().equals(station)) {
                status.put(block, status(found, generator));
            }
        });
        return Map.copyOf(status);
    }

    private Gravity status(Station station, Generator generator) {
        if (generator == null || !eligible(station) || installed && !linked) {
            return Gravity.UNAVAILABLE;
        }
        return !generator.on() ? Gravity.OFF : running(generator, clock.now()) ? Gravity.RUNNING : Gravity.UNPOWERED;
    }

    private boolean running(Generator generator, Instant now) {
        return generator.on() && (!installed || linked && generator.until() != null && now.isBefore(generator.until()));
    }

    CompletableFuture<Result<Void>> request(PlayerId actor, Spot block, boolean on) {
        return blocks.onWorld(block, () -> switchAt(actor, block, on));
    }

    @Override
    public Result<Void> switchAt(PlayerId actor, Spot block, boolean on) {
        Station station = station(block);
        if (station == null || !station.has(actor)) {
            return Result.failure(
                    Error.failure("Gravity.Trust", "Only the station owner and trusted members can switch gravity"));
        }
        Generator current = loaded.get(block);
        if (current == null || on && (!eligible(station) || installed && !linked)) {
            return Result.failure(Error.failure("Gravity.Unavailable", "This generator cannot run"));
        }
        if (current.on() != on) {
            if (!blocks.save(block, on)) {
                return Result.failure(Error.failure("Gravity.Unavailable", "This generator could not be saved"));
            }
            loaded.put(block, Generator.switched(on));
            tick(block.world());
        }
        return Result.success();
    }

    @Override
    public void power(boolean installed, boolean linked) {
        this.installed = installed;
        this.linked = linked;
        loaded.replaceAll((block, generator) -> Generator.switched(generator.on()));
        loaded.keySet().stream().map(Spot::world).distinct().forEach(this::tick);
    }

    @Override
    public long wants(Spot block) {
        if (!installed || !linked || !eligible(station(block))) {
            return 0;
        }
        Generator now = loaded.computeIfPresent(
                block, (at, old) -> old.on() ? new Generator(true, clock.now(), old.until()) : old);
        return now != null && now.on() ? WATTS : 0;
    }

    @Override
    public void delivered(Spot block, long joules) {
        if (!installed || !linked || !eligible(station(block))) {
            return;
        }
        Instant now = clock.now();
        loaded.computeIfPresent(
                block,
                (at, old) -> !old.on() || old.asked() == null
                        ? old
                        : new Generator(true, null, joules >= ENOUGH ? now.plusMillis(GRACE_MILLIS) : null));
        tick(block.world());
    }

    @Override
    public GravityBlocks.View view(PlayerId player, Spot block, Spot feet) {
        Station station = station(block);
        Generator generator = loaded.get(block);
        boolean on = generator != null && generator.on();
        boolean allowed = generator != null
                && station != null
                && station.has(player)
                && (on || eligible(station) && (!installed || linked));
        String power = generator == null
                ? "missing"
                : !eligible(station)
                        ? "station_closed"
                        : installed && !linked
                                ? "link_unavailable"
                                : status(station, generator).name().toLowerCase(Locale.ROOT);
        String covered = covering(feet);
        String room = covered == null
                ? "checking"
                : rooms.geometry(feet, covered)
                        .map(result -> switch (result.end()) {
                            case OPEN -> "open";
                            case CLOSED -> "closed";
                            case TOO_BIG -> result.beyondReach() ? "reach_limit" : "size_limit";
                            case NOT_LOADED -> "checking";
                        })
                        .orElse("checking");
        return new GravityBlocks.View(
                text(player, power),
                text(player, room)
                        .replace("{size}", Integer.toString(rooms.sizeLimit()))
                        .replace("{reach}", Integer.toString(rooms.reachLimit())),
                on,
                allowed);
    }

    private String text(PlayerId player, String key) {
        return texts.text(player, "multiversaltale.gravity." + key);
    }
}
