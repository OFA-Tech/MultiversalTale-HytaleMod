package net.ofatech.multiversaltale.application.room;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Room;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.model.room.RoomChange;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.domain.model.room.RoomStatus;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Workers;

/** The machines of one world, which share one search at a time. */
final class WorldRooms {

    private final String world;

    /** A tick's search stops after this long, on top of the block limit. */
    private static final Duration BUDGET = Duration.ofNanos(500_000);

    /** Blocks between two looks at the time, and the least a tick searches however slow the server is. */
    private static final int SLICE = 64;

    private final Clock clock;
    private final Workers workers;
    private final ClosedSpaces closed = new ClosedSpaces();

    /** A broken machine stays here until its last air is gone, even when a new one stands in its place. */
    private final List<Machine> machines = new ArrayList<>();

    private AirBlocks blocks;
    private Machine searching;
    private AirSearch search;

    /** The closed search's room being made aside, or null while the search still runs. */
    private FutureTask<Room> sorting;

    /** Whether something had already changed when the sorting began, so a later look cannot tell what changed since. */
    private boolean changedBefore;

    /** What {@link AirBlocks#rules} answered when the search started. */
    private int rules;

    WorldRooms(String world, Clock clock, Workers workers) {
        this.world = world;
        this.clock = clock;
        this.workers = workers;
    }

    synchronized void load(Cell cell, SavedRoom saved, boolean runByMod, Instant now) {
        find(cell)
                .ifPresentOrElse(
                        kept -> kept.loadAgain(now), () -> machines.add(new Machine(cell, saved, runByMod, now)));
    }

    synchronized void unload(Cell cell) {
        find(cell).ifPresent(Machine::unload);
    }

    synchronized void broken(Cell cell, Instant now) {
        find(cell).ifPresent(machine -> machine.breakDown(now));
    }

    synchronized void switchTo(Cell cell, boolean on, Instant now) {
        find(cell).ifPresent(machine -> machine.switchTo(on, now));
    }

    /** The machines whose mod has to be asked now. */
    synchronized List<Cell> toAsk(Instant now) {
        return machines.stream()
                .filter(machine -> machine.asks(now))
                .map(machine -> machine.cell)
                .toList();
    }

    /** @param limit how many blocks the mod can fill, 0 if the machine does not run */
    synchronized void answered(Cell cell, int limit, Instant now) {
        find(cell).ifPresent(machine -> machine.answered(limit, now));
    }

    synchronized Optional<RoomStatus> status(Cell cell, boolean needed, Machine.Limits limits, Instant now) {
        return find(cell)
                .map(machine -> machine.status(
                        needed,
                        machines.stream().anyMatch(other -> other != machine && other.keepsAirAround(machine)),
                        limits,
                        now));
    }

    synchronized RoomAir around(Spot head, int reach) {
        Cell at = Rooms.cell(head);
        if (machines.stream().anyMatch(machine -> machine.holds(head, at, blocks))) {
            return RoomAir.FULL;
        }
        return machines.stream().anyMatch(machine -> machine.unsure(at, reach)) ? RoomAir.UNSURE : RoomAir.NONE;
    }

    synchronized RoomAir atRespawn(Spot head, Machine.Limits limits) {
        Cell at = Rooms.cell(head);
        if (machines.stream().anyMatch(machine -> machine.confirmedAt(head, at, blocks, limits))) {
            return RoomAir.FULL;
        }
        if (machines.stream()
                .anyMatch(machine -> !machine.unloaded()
                        && (machine.unsure(at, limits.reach())
                                || machine.holds(head, at, blocks)
                                        && machine.ends().isEmpty()))) {
            return RoomAir.UNSURE;
        }
        return RoomAir.NONE;
    }

    synchronized Optional<RoomEnd> ending(Spot head, Instant now) {
        Cell at = Rooms.cell(head);
        List<Machine> here = machines.stream()
                .filter(machine -> machine.holds(head, at, blocks))
                .toList();
        if (here.stream().anyMatch(machine -> machine.ends().isEmpty())) {
            return Optional.empty();
        }
        return here.stream()
                .max(Comparator.comparing(machine -> machine.ends().orElseThrow()))
                .map(machine -> machine.ending(machine.ends().orElseThrow(), now));
    }

    /** @param heads where players are in this world */
    synchronized List<RoomChange> tick(
            AirBlocks blocks,
            boolean needed,
            Machine.Limits limits,
            int most,
            Collection<Cell> heads,
            Collection<ClosedSpaces.Seed> feet,
            Collection<ClosedSpaces.Seed> toSearch,
            Instant now,
            Consumer<Cell> notSearched) {
        this.blocks = blocks;
        List<RoomChange> changes = new ArrayList<>();
        for (Machine machine : List.copyOf(machines)) {
            if (needed && machine.pass(now, machine == searching ? search : null, limits)) {
                stopSearch();
            }
            if (needed && machine.doubtIsOver(now)) {
                notSearched.accept(machine.cell);
            }
            boolean left = machine.unloaded()
                    && heads.stream().noneMatch(head -> Room.distance(machine.cell, head) <= limits.reach());
            if (left || machine.over() || !needed && machine.broken()) {
                machines.remove(machine);
                if (machine.broken()) {
                    machine.tell(needed)
                            .ifPresent(told -> changes.add(new RoomChange(
                                    world,
                                    machine.cell,
                                    told.before(),
                                    told.now(),
                                    told.saved(),
                                    told.hadAir(),
                                    true)));
                }
            }
        }
        if (searching != null && (!needed || !machines.contains(searching) || !searching.searches())) {
            stopSearch();
        }
        Instant started = clock.now();
        int left = needed ? search(limits, most, heads, now, started) : most;
        closed.keep(feet, toSearch, blocks, limits);
        while (searching == null && left > 0 && (left == most || withinBudget(started))) {
            int visited = closed.search(blocks, limits, workers, Math.min(left, SLICE));
            if (visited < 0) {
                break;
            }
            left -= Math.max(1, visited);
        }
        for (Machine machine : machines) {
            if (!machine.broken() && !machine.unloaded()) {
                machine.tell(needed)
                        .ifPresent(told -> changes.add(new RoomChange(
                                world, machine.cell, told.before(), told.now(), told.saved(), told.hadAir(), false)));
            }
        }
        return changes;
    }

    synchronized Optional<AirSearch.Geometry> closedSpace(String station, Cell cell) {
        return closed.answer(new ClosedSpaces.Seed(station, cell));
    }

    /**
     * The distinct air cells of the known closed rooms of the machines in the 3 by 3 chunks around this station's
     * middle, or empty when the land is not loaded, the world does not need air, or any machine there is not yet known.
     * The station is the 3 by 3 chunks around its middle (block >> 5, difference at most 1 on x and z), the same as
     * {@link net.ofatech.multiversaltale.domain.model.station.Stations#near}. Only machines whose own cell is inside
     * count, and of their rooms only cells inside; all in one {@link HashSet}, so shared cells count once.
     */
    synchronized OptionalInt stationAir(int chunkX, int chunkZ, boolean needed) {
        if (!needed || blocks == null) {
            return OptionalInt.empty();
        }
        for (int x = chunkX - 1; x <= chunkX + 1; x++) {
            for (int z = chunkZ - 1; z <= chunkZ + 1; z++) {
                if (blocks.changes(new Area(x, 120 >> 5, z)) == AirBlocks.NOT_LOADED) {
                    return OptionalInt.empty();
                }
            }
        }
        Set<Cell> cells = new HashSet<>();
        for (Machine machine : List.copyOf(machines)) {
            if (!inside(machine.cell, chunkX, chunkZ)) {
                continue;
            }
            Optional<Set<Cell>> machineCells = machine.cells();
            if (machineCells.isEmpty()) {
                return OptionalInt.empty();
            }
            for (Cell cell : machineCells.get()) {
                if (inside(cell, chunkX, chunkZ)) {
                    cells.add(cell);
                }
            }
        }
        return OptionalInt.of(cells.size());
    }

    private static boolean inside(Cell cell, int chunkX, int chunkZ) {
        return Math.abs((cell.x() >> 5) - chunkX) <= 1 && Math.abs((cell.z() >> 5) - chunkZ) <= 1;
    }

    private boolean withinBudget(Instant started) {
        return Duration.between(started, clock.now()).compareTo(BUDGET) < 0;
    }

    private int search(Machine.Limits limits, int most, Collection<Cell> heads, Instant now, Instant started) {
        int left = most;
        while (true) {
            if (sorting != null && blocks.rules() == rules) {
                if (!sorting.isDone()) {
                    return left;
                }
                use(now);
            }
            if (left <= 0 || left < most && !withinBudget(started)) {
                return left;
            }
            if (searching == null) {
                Optional<Machine> next = machines.stream()
                        .filter(machine -> machine.due(now))
                        .min(Comparator.comparingInt((Machine machine) -> machine.priority(heads.stream(), now))
                                .thenComparing(Machine::queuedSince));
                if (next.isEmpty()) {
                    return left;
                }
                searching = next.get();
                start(limits, now);
            } else if (blocks.rules() != rules) {
                start(limits, now);
            }
            left -= search.run(Math.min(left, SLICE));
            // What was read may be wrong, and a wrong end could cost a room its air.
            if (rules == AirBlocks.NOT_ASKED || blocks.rules() != rules) {
                return left;
            }
            Optional<AirSearch.End> end = search.end();
            if (end.equals(Optional.of(AirSearch.End.CLOSED))) {
                changedBefore = search.changed();
                sorting = new FutureTask<>(search.sorting());
                workers.aside(sorting);
            } else if (end.isPresent()) {
                searching.found(search, null, now);
                stopSearch();
            }
        }
    }

    /** Takes the sorted room, unless the room changed while it was sorted. */
    private void use(Instant now) {
        if (sorting.state() != Future.State.SUCCESS || !changedBefore && search.changed()) {
            searching.again(now);
        } else {
            searching.found(search, sorting.resultNow(), now);
        }
        stopSearch();
    }

    private void start(Machine.Limits limits, Instant now) {
        rules = blocks.rules();
        search = searching.search(blocks, limits, now);
        sorting = null;
    }

    private void stopSearch() {
        searching = null;
        search = null;
        sorting = null;
    }

    private Optional<Machine> find(Cell cell) {
        return machines.stream()
                .filter(machine -> !machine.broken() && machine.cell.equals(cell))
                .findFirst();
    }
}
