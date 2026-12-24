package net.ofatech.multiversaltale.application.room;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Room;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.model.room.RoomChange;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.domain.model.room.RoomStatus;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;

/** The machines of one world, which share one search at a time. */
final class WorldRooms {

    private final String world;

    /** A broken machine stays here until its last air is gone, even when a new one stands in its place. */
    private final List<Machine> machines = new ArrayList<>();

    private AirBlocks blocks;
    private Machine searching;
    private AirSearch search;

    /** What {@link AirBlocks#rules} answered when the search started. */
    private int rules;

    WorldRooms(String world) {
        this.world = world;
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
        if (needed) {
            search(limits, most, heads, now);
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

    private void search(Machine.Limits limits, int most, Collection<Cell> heads, Instant now) {
        int left = most;
        while (left > 0) {
            if (searching == null) {
                Optional<Machine> next = machines.stream()
                        .filter(machine -> machine.due(now))
                        .min(Comparator.comparingInt((Machine machine) -> machine.priority(heads.stream()))
                                .thenComparing(Machine::queuedSince));
                if (next.isEmpty()) {
                    return;
                }
                searching = next.get();
                start(limits, now);
            } else if (blocks.rules() != rules) {
                start(limits, now);
            }
            left -= search.run(left);
            // What was read may be wrong, and a wrong end could cost a room its air.
            if (rules == AirBlocks.NOT_ASKED
                    || blocks.rules() != rules
                    || search.end().isEmpty()) {
                return;
            }
            searching.found(search, now);
            stopSearch();
        }
    }

    private void start(Machine.Limits limits, Instant now) {
        rules = blocks.rules();
        search = searching.search(blocks, limits, now);
    }

    private void stopSearch() {
        searching = null;
        search = null;
    }

    private Optional<Machine> find(Cell cell) {
        return machines.stream()
                .filter(machine -> !machine.broken() && machine.cell.equals(cell))
                .findFirst();
    }
}
