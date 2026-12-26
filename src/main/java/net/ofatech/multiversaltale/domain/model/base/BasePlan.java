package net.ofatech.multiversaltale.domain.model.base;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.room.Cell;

/** What a launch base is made of, built from Hytale's own blocks and our Air Maker. */
public final class BasePlan {

    public static final String PAD = "Rock_Stone_Brick_Smooth";
    public static final String WALL = "Metal_Iron_Smooth";
    public static final String DOOR = "Furniture_Village_Door";
    public static final String LIGHT = "Furniture_Temple_Light_Lantern";
    public static final String AIR_MAKER = "MT_Air_Maker";

    /** Blocks from the middle of the pad to its edge. */
    private static final int PAD_REACH = 7;

    private static final int HEIGHT = 5;

    private BasePlan() {}

    /**
     * @param part where
     * @param block the item of the block
     * @param rest true for the second cell of a block that fills two: it is never set by itself
     */
    public record Part(Cell part, String block, boolean rest) {}

    /** In the order to build: from the ground up. */
    public static List<Part> parts(LaunchBase base) {
        Map<Cell, Part> parts = new LinkedHashMap<>();
        for (int x = -PAD_REACH; x <= PAD_REACH; x++) {
            for (int z = -PAD_REACH; z <= PAD_REACH; z++) {
                put(parts, base, x, 0, z, PAD, false);
            }
        }
        // The hut: 7 by 7 at the back of the pad, its door towards the admin.
        for (int y = 1; y <= 4; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -6; z <= 0; z++) {
                    boolean side = x == -3 || x == 3 || z == -6 || z == 0;
                    boolean doorway = x == 0 && z == 0 && y <= 2;
                    if (y == 4 || side && !doorway) {
                        put(parts, base, x, y, z, WALL, false);
                    }
                }
            }
        }
        put(parts, base, 0, 1, 0, DOOR, false);
        put(parts, base, 0, 2, 0, DOOR, true);
        put(parts, base, -2, 1, -5, LIGHT, false);
        put(parts, base, 2, 1, -5, LIGHT, false);
        if (base.air()) {
            put(parts, base, 0, 1, -5, AIR_MAKER, false);
        }
        return List.copyOf(parts.values());
    }

    /**
     * Everything that must be empty to place it, and hold nothing but our blocks to remove it: the building and one
     * block around and above it, where something could be fixed to it.
     */
    public static List<Cell> room(LaunchBase base) {
        List<Cell> cells = new ArrayList<>();
        for (int y = 0; y <= HEIGHT; y++) {
            for (int x = -PAD_REACH - 1; x <= PAD_REACH + 1; x++) {
                for (int z = -PAD_REACH - 1; z <= PAD_REACH + 1; z++) {
                    cells.add(at(base, x, y, z));
                }
            }
        }
        return cells;
    }

    /** What the pad stands on: all of it must be solid. */
    public static List<Cell> ground(LaunchBase base) {
        List<Cell> cells = new ArrayList<>();
        for (int x = -PAD_REACH; x <= PAD_REACH; x++) {
            for (int z = -PAD_REACH; z <= PAD_REACH; z++) {
                cells.add(at(base, x, -1, z));
            }
        }
        return cells;
    }

    /** The middle of the pad of a base placed by somebody standing here: far enough not to be built into it. */
    public static Cell ahead(Cell feet, int facing) {
        return turn(feet, 0, 0, -(PAD_REACH + 2), facing);
    }

    private static Cell at(LaunchBase base, int x, int y, int z) {
        return turn(base.centre(), x, y, z, base.facing());
    }

    private static Cell turn(Cell from, int x, int y, int z, int facing) {
        for (int i = 0; i < facing; i++) {
            int was = x;
            x = z;
            z = -was;
        }
        return new Cell(from.x() + x, from.y() + y, from.z() + z);
    }

    private static void put(Map<Cell, Part> parts, LaunchBase base, int x, int y, int z, String block, boolean rest) {
        Cell cell = at(base, x, y, z);
        parts.put(cell, new Part(cell, block, rest));
    }
}
