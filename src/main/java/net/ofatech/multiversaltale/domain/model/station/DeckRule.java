package net.ofatech.multiversaltale.domain.model.station;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;

/** The 7 by 7 floor of a new station, which never takes the place of anything. */
public final class DeckRule {

    public static final String EMPTY = "Empty";
    public static final String FLOOR = "Rock_Stone";
    /** Blocks from the middle to the edge. */
    public static final int REACH = 3;

    /** The blocks of one world, read and written on its thread. */
    public interface Blocks {

        /** Empty when it is not known, as for land that is not loaded. */
        Optional<String> at(int x, int y, int z);

        void set(int x, int y, int z, String block);
    }

    private DeckRule() {}

    /** All of the floor, or nothing of it. Call it as one step, so nothing is built between the look and the write. */
    public static StationDeck.Outcome place(Blocks blocks, Spot middle) {
        List<int[]> cells = cells(middle);
        for (int[] cell : cells) {
            Optional<String> there = blocks.at(cell[0], cell[1], cell[2]);
            if (there.isEmpty()) {
                return StationDeck.Outcome.UNKNOWN;
            }
            if (!there.get().equals(EMPTY)) {
                return StationDeck.Outcome.TAKEN;
            }
        }
        int written = 0;
        try {
            for (int[] cell : cells) {
                blocks.set(cell[0], cell[1], cell[2], FLOOR);
                written++;
            }
        } catch (RuntimeException e) {
            for (int[] cell : cells.subList(0, written)) {
                blocks.set(cell[0], cell[1], cell[2], EMPTY);
            }
            throw e;
        }
        return StationDeck.Outcome.PLACED;
    }

    /** Empties what still is floor. False when some of it could not be read. */
    public static boolean remove(Blocks blocks, Spot middle) {
        boolean all = true;
        for (int[] cell : cells(middle)) {
            Optional<String> there = blocks.at(cell[0], cell[1], cell[2]);
            all &= there.isPresent();
            if (there.filter(FLOOR::equals).isPresent()) {
                blocks.set(cell[0], cell[1], cell[2], EMPTY);
            }
        }
        return all;
    }

    private static List<int[]> cells(Spot middle) {
        List<int[]> cells = new ArrayList<>();
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                cells.add(new int[] {(int) middle.x() + dx, (int) middle.y(), (int) middle.z() + dz});
            }
        }
        return cells;
    }
}
