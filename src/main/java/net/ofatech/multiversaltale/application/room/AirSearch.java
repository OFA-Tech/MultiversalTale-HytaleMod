package net.ofatech.multiversaltale.application.room;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Room;
import net.ofatech.multiversaltale.domain.model.room.Side;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;

/** Follows the air from a machine, evenly in all directions and a few blocks at a time. */
public final class AirSearch {

    public enum End {
        /** There is nothing left to visit. */
        CLOSED,
        /** The air reached a position with nothing above it up to the sky. */
        OPEN,
        /** The air passed the size or the distance limit. */
        TOO_BIG,
        NOT_LOADED
    }

    public record Geometry(End end, boolean beyondReach) {}

    private final AirBlocks blocks;
    private final Cell machine;
    private final int limit;
    private final int reach;
    private final boolean geometry;

    /** The change count of every area, from the first time something was read there. */
    private final Map<Area, Integer> seen = new HashMap<>();

    private Area lastArea;

    /** What was found, in the order it was found, and for each the place in this list it was reached from. */
    private int[] found;

    private int[] from;
    /** The same as {@link #found}, to look up in: open addressing, 0 is free. */
    private int[] table;

    private int size;
    private int visited;

    private End end;
    private boolean beyondReach;

    /** The positions of a closed room, in the order found. Nothing changes it any more. */
    private int[] closed;

    private List<Cell> way = List.of();

    public AirSearch(AirBlocks blocks, Cell machine, int limit, int reach) {
        this(blocks, machine, limit, reach, false);
    }

    static AirSearch geometry(AirBlocks blocks, Cell cell, int limit, int reach) {
        return new AirSearch(blocks, cell, limit, reach, true);
    }

    private AirSearch(AirBlocks blocks, Cell machine, int limit, int reach, boolean geometry) {
        this.geometry = geometry;
        this.blocks = blocks;
        this.machine = machine;
        this.limit = limit;
        this.reach = Math.min(reach, Room.MOST_REACH);
    }

    /** Visits at most this many positions and says how many it were. Does nothing once the search has ended. */
    public int run(int most) {
        if (end != null) {
            return 0;
        }
        if (found == null) {
            start();
        } else if (unloaded()) {
            giveUp(End.NOT_LOADED, -1, machine);
        }
        int done = 0;
        while (end == null && done < most && visited < size) {
            visit(visited++);
            done++;
        }
        if (end == null && visited == size) {
            closed = Arrays.copyOf(found, size);
            end(End.CLOSED);
        }
        return done;
    }

    /** Empty while the search is still going on. */
    public Optional<End> end() {
        return Optional.ofNullable(end);
    }

    /** Only there when the search ended closed. Sorts, which takes long for a large room. */
    public Optional<Room> room() {
        return Optional.ofNullable(closed).map(entries -> new Room(machine, entries));
    }

    /**
     * Makes {@link #room} on whichever thread runs it, for a search that ended closed, and hands the positions over, so
     * that the search no longer holds them.
     */
    boolean hasCells() {
        return closed != null;
    }

    Callable<Room> sorting() {
        Cell from = machine;
        int[] entries = closed;
        closed = null;
        return () -> new Room(from, entries);
    }

    /** The shortest way from the machine to where the search gave up. Empty when it ended closed. */
    public List<Cell> way() {
        return way;
    }

    /** Whether a block changed, or land loaded or unloaded, where the search has read since it read there first. */
    public boolean changed() {
        return seen.entrySet().stream().anyMatch(entry -> blocks.changes(entry.getKey()) != entry.getValue());
    }

    Geometry geometryResult() {
        return new Geometry(end, beyondReach);
    }

    Map<Area, Integer> readings() {
        return Map.copyOf(seen);
    }

    private void start() {
        if (!loaded(machine)) {
            giveUp(End.NOT_LOADED, -1, machine);
            return;
        }
        int pockets = shape(machine).pockets();
        if (geometry && (pockets == 0 || blocks.openToSky(machine))) {
            giveUp(End.OPEN, -1, machine);
            return;
        }
        found = new int[limit];
        from = new int[limit];
        table = new int[Integer.highestOneBit(limit) * 4];
        for (int pocket = 0; pocket < pockets && end == null; pocket++) {
            add(machine, pocket, -1);
        }
    }

    private void visit(int index) {
        Cell cell = Room.cell(machine, found[index]);
        int pocket = Room.pocket(found[index]);
        BlockShape shape = shape(cell);
        for (Side side : Side.values()) {
            Cell next = cell.next(side);
            if (!loaded(next)) {
                if (!shape.reached(pocket, side, BlockShape.EMPTY).isEmpty()) {
                    giveUp(End.NOT_LOADED, index, next);
                    return;
                }
                continue;
            }
            for (int reached : shape.reached(pocket, side, shape(next))) {
                add(next, reached, index);
                if (end != null) {
                    return;
                }
            }
        }
    }

    private void add(Cell cell, int pocket, int cameFrom) {
        if (Room.distance(machine, cell) > reach) {
            beyondReach = true;
            giveUp(End.TOO_BIG, cameFrom, cell);
            return;
        }
        int entry = Room.entry(machine, cell, pocket);
        int slot = slot(entry);
        if (table[slot] == entry) {
            return;
        }
        if ((!geometry || cameFrom >= 0) && blocks.openToSky(cell)) {
            giveUp(End.OPEN, cameFrom, cell);
        } else if (size == limit) {
            giveUp(End.TOO_BIG, cameFrom, cell);
        } else {
            table[slot] = entry;
            found[size] = entry;
            from[size++] = cameFrom;
        }
    }

    private int slot(int entry) {
        int slot = (entry * 0x9E3779B9) >>> Integer.numberOfLeadingZeros(table.length - 1);
        while (table[slot] != 0 && table[slot] != entry) {
            slot = (slot + 1) % table.length;
        }
        return slot;
    }

    /** A machine that fills its block would be cut off from its own room, so its block counts as free. */
    private BlockShape shape(Cell cell) {
        BlockShape shape = blocks.shape(cell);
        return !geometry && shape.pockets() == 0 && cell.equals(machine) ? BlockShape.EMPTY : shape;
    }

    /** Land read at an earlier turn that is gone by now: reading it again would fail. */
    private boolean unloaded() {
        boolean gone = false;
        for (var entry : seen.entrySet()) {
            if (entry.getValue() != AirBlocks.NOT_LOADED && blocks.changes(entry.getKey()) == AirBlocks.NOT_LOADED) {
                entry.setValue(AirBlocks.NOT_LOADED);
                gone = true;
            }
        }
        return gone;
    }

    private boolean loaded(Cell cell) {
        Area area = cell.area();
        if (area.equals(lastArea)) {
            return true;
        }
        if (seen.computeIfAbsent(area, blocks::changes) == AirBlocks.NOT_LOADED) {
            return false;
        }
        lastArea = area;
        return true;
    }

    private void giveUp(End reason, int cameFrom, Cell last) {
        LinkedList<Cell> cells = new LinkedList<>(List.of(last));
        for (int index = cameFrom; index >= 0; index = from[index]) {
            cells.addFirst(Room.cell(machine, found[index]));
        }
        way = List.copyOf(cells);
        end(reason);
    }

    /** The working memory goes away with the end of the search. */
    private void end(End reason) {
        if (geometry && (reason == End.OPEN || reason == End.TOO_BIG) && visited > 0) {
            closed = Arrays.copyOf(found, visited);
        }
        end = reason;
        found = null;
        from = null;
        table = null;
    }
}
