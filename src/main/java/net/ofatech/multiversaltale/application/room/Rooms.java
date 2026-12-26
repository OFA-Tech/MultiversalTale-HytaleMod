package net.ofatech.multiversaltale.application.room;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.model.room.RoomChange;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.domain.model.room.RoomStatus;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.domain.ports.system.Workers;

/** All rooms that hold air. Questions about a spot are looked up and never start a search. */
public final class Rooms {

    private final Places places;
    private final Clock clock;
    private final Workers workers;
    private final Map<String, WorldRooms> worlds = new ConcurrentHashMap<>();
    private final Map<PlayerId, Spot> players = new ConcurrentHashMap<>();
    private final List<Consumer<RoomChange>> listeners = new CopyOnWriteArrayList<>();
    private volatile PlaceSettings settings;
    private volatile Log log;
    private volatile AirServices others;

    public Rooms(Places places, Clock clock, Workers workers) {
        this.places = places;
        this.clock = clock;
        this.workers = workers;
    }

    /** Nothing is searched before this. */
    public void start(PlaceSettings settings, Log log) {
        this.log = log;
        this.settings = settings;
    }

    public void stop() {
        settings = null;
        others = null;
        worlds.clear();
        players.clear();
        listeners.clear();
    }

    /** @param listener called on the thread of the machine's world */
    public void onChange(Consumer<RoomChange> listener) {
        listeners.add(listener);
    }

    /** @param runByMod whether another mod says if it runs and how much it can fill */
    public void load(String world, Cell machine, SavedRoom saved, boolean runByMod) {
        worlds.computeIfAbsent(world, name -> new WorldRooms(name, clock, workers))
                .load(machine, saved, runByMod, clock.now());
    }

    /** Who says whether the machines of other mods run. Until then they do not. */
    public void askOthers(AirServices services) {
        others = services;
    }

    /** Its room stays as it was while a player is near. */
    public void unload(String world, Cell machine) {
        in(world).ifPresent(rooms -> rooms.unload(machine));
    }

    public void broken(String world, Cell machine) {
        in(world).ifPresent(rooms -> rooms.broken(machine, clock.now()));
    }

    /** What a block has saved is enough to go on when the world opens again. */
    public void closed(String world) {
        worlds.remove(world);
    }

    public void switchTo(String world, Cell machine, boolean on) {
        in(world).ifPresent(rooms -> rooms.switchTo(machine, on, clock.now()));
    }

    /** Empty where no machine is known. */
    public Optional<RoomStatus> status(String world, Cell machine) {
        PlaceSettings now = settings;
        return now == null
                ? Optional.empty()
                : in(world).flatMap(rooms -> rooms.status(machine, needed(world), limits(now), clock.now()));
    }

    /** Call on every tick of a world, on its thread, always with the same blocks. */
    public void tick(String world, AirBlocks blocks) {
        PlaceSettings now = settings;
        WorldRooms rooms = worlds.get(world);
        if (now == null || rooms == null) {
            return;
        }
        List<Cell> heads = players.values().stream()
                .filter(head -> head.world().equals(world))
                .map(Rooms::cell)
                .toList();
        boolean needed = needed(world);
        if (needed) {
            askOthers(world, rooms);
        }
        List<RoomChange> changes = rooms.tick(
                blocks,
                needed,
                limits(now),
                now.roomSpeed(),
                heads,
                clock.now(),
                machine -> log.warn("The room of the Air Maker at %d, %d, %d in %s held air before, but could not be"
                                .formatted(machine.x(), machine.y(), machine.z(), world)
                        + " searched for 30 seconds. Until it is, it gives no air."));
        changes.forEach(change -> listeners.forEach(listener -> listener.accept(change)));
    }

    /** Outside the lock of the world, because a mod may ask us something in turn, or wait for another world that does. */
    private void askOthers(String world, WorldRooms rooms) {
        AirServices mods = others;
        for (Cell machine : rooms.toAsk(clock.now())) {
            int limit = mods == null ? 0 : mods.airLimit(world, machine).orElse(0);
            rooms.answered(machine, limit, clock.now());
        }
    }

    public RoomAir around(Spot head) {
        PlaceSettings now = settings;
        return now == null
                ? RoomAir.NONE
                : in(head.world())
                        .map(rooms -> rooms.around(head, now.roomReach()))
                        .orElse(RoomAir.NONE);
    }

    /** Empty where no room holds air, and where at least one goes on holding it. */
    public Optional<RoomEnd> ending(Spot head) {
        return in(head.world()).flatMap(rooms -> rooms.ending(head, clock.now()));
    }

    public void playerAt(PlayerId player, Spot head) {
        players.put(player, head);
    }

    public void playerLeft(PlayerId player) {
        players.remove(player);
    }

    static Cell cell(Spot spot) {
        return new Cell((int) Math.floor(spot.x()), (int) Math.floor(spot.y()), (int) Math.floor(spot.z()));
    }

    private Optional<WorldRooms> in(String world) {
        return Optional.ofNullable(worlds.get(world));
    }

    private boolean needed(String world) {
        return places.in(world)
                .filter(place -> Air.of(place.pressure(), place.air()) != Air.BREATHABLE)
                .isPresent();
    }

    private static Machine.Limits limits(PlaceSettings settings) {
        return new Machine.Limits(settings.roomSize(), settings.roomReach());
    }
}
