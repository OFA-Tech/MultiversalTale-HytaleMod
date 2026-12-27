package net.ofatech.multiversaltale.domain.model.room;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * The positions air reaches from one machine. Each is one number: the distance to the machine on three axes and the
 * pocket, 8 bits each. That makes 128 KiB for the largest room.
 */
public final class Room {

    /** The furthest a room can reach from its machine on each axis. */
    public static final int MOST_REACH = 127;

    private static final int MIDDLE = MOST_REACH + 1;

    private final Cell machine;
    private final int[] entries;

    public Room(Cell machine, int[] entries) {
        this.machine = machine;
        this.entries = entries.clone();
        Arrays.sort(this.entries);
    }

    /** Never 0. The cell must be within {@link #MOST_REACH} of the machine. */
    public static int entry(Cell machine, Cell cell, int pocket) {
        return (cell.x() - machine.x() + MIDDLE) << 24
                | (cell.y() - machine.y() + MIDDLE) << 16
                | (cell.z() - machine.z() + MIDDLE) << 8
                | pocket;
    }

    public static Cell cell(Cell machine, int entry) {
        return new Cell(
                machine.x() + (entry >>> 24) - MIDDLE,
                machine.y() + (entry >>> 16 & 0xFF) - MIDDLE,
                machine.z() + (entry >>> 8 & 0xFF) - MIDDLE);
    }

    public static int pocket(int entry) {
        return entry & 0xFF;
    }

    /** How far apart two positions are on the axis where they are furthest apart. */
    public static int distance(Cell one, Cell other) {
        return Math.max(
                Math.abs(one.x() - other.x()), Math.max(Math.abs(one.y() - other.y()), Math.abs(one.z() - other.z())));
    }

    public int size() {
        return entries.length;
    }

    /** Every block this room holds air at, each once. Two entries are the same block when {@code entry >> 8} is equal. */
    public Set<Cell> cells() {
        Set<Cell> found = new HashSet<>();
        for (int entry : entries) {
            found.add(cell(machine, entry));
        }
        return found;
    }

    public boolean has(Cell cell, int pocket) {
        return distance(machine, cell) <= MOST_REACH && Arrays.binarySearch(entries, entry(machine, cell, pocket)) >= 0;
    }

    /** Whether any pocket of this block belongs to the room. */
    public boolean has(Cell cell) {
        if (distance(machine, cell) > MOST_REACH) {
            return false;
        }
        int first = entry(machine, cell, 0);
        int found = Arrays.binarySearch(entries, first);
        int at = found >= 0 ? found : -found - 1;
        return at < entries.length && entries[at] >> 8 == first >> 8;
    }
}
