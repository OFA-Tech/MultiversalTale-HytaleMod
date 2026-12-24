package net.ofatech.multiversaltale.domain.model.place;

import java.util.Optional;

/** Finds where a player can arrive without falling, drowning or being stuck. */
public final class SafeSpot {

    /** Blocks searched to each side, down and up. */
    public static final int SIDE = 4;

    public static final int DOWN = 128;
    public static final int UP = 64;

    /** A drop that does not hurt. */
    private static final int SMALL_DROP = 3;

    private SafeSpot() {}

    public interface Blocks {

        /** Nothing here that stops, drowns or hurts a player. */
        boolean free(int x, int y, int z);

        /** A player can stand on this. */
        boolean solid(int x, int y, int z);
    }

    /** The spot itself if it is good, or else the nearest one with solid ground. */
    public static Optional<Spot> onGround(Blocks blocks, Spot wanted) {
        int x = floor(wanted.x());
        int y = floor(wanted.y());
        int z = floor(wanted.z());
        if (fits(blocks, x, y, z) && groundCloseBelow(blocks, x, y, z)) {
            return Optional.of(wanted);
        }
        // Close by at about the same height first, so a covered spot does not lead to a roof.
        return search(blocks, wanted, SMALL_DROP, SMALL_DROP).or(() -> search(blocks, wanted, DOWN, UP));
    }

    /** For places without ground: the spot itself, or the first room above it. */
    public static Optional<Spot> floating(Blocks blocks, Spot wanted) {
        int x = floor(wanted.x());
        int y = floor(wanted.y());
        int z = floor(wanted.z());
        if (fits(blocks, x, y, z)) {
            return Optional.of(wanted);
        }
        for (int up = 1; up <= UP; up++) {
            if (fits(blocks, x, y + up, z)) {
                return Optional.of(middle(wanted, x, y + up, z));
            }
        }
        return Optional.empty();
    }

    private static Optional<Spot> search(Blocks blocks, Spot wanted, int down, int up) {
        int x = floor(wanted.x());
        int y = floor(wanted.y());
        int z = floor(wanted.z());
        for (int ring = 0; ring <= SIDE; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    for (int dy = 0; dy <= Math.max(down, up); dy++) {
                        if (dy <= down && stands(blocks, x + dx, y - dy, z + dz)) {
                            return Optional.of(middle(wanted, x + dx, y - dy, z + dz));
                        }
                        if (dy <= up && stands(blocks, x + dx, y + dy, z + dz)) {
                            return Optional.of(middle(wanted, x + dx, y + dy, z + dz));
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static boolean groundCloseBelow(Blocks blocks, int x, int y, int z) {
        for (int below = 1; below <= SMALL_DROP; below++) {
            if (blocks.solid(x, y - below, z)) {
                return true;
            }
            if (!blocks.free(x, y - below, z)) {
                return false;
            }
        }
        return false;
    }

    private static boolean stands(Blocks blocks, int x, int y, int z) {
        return blocks.solid(x, y - 1, z) && fits(blocks, x, y, z);
    }

    private static boolean fits(Blocks blocks, int x, int y, int z) {
        return blocks.free(x, y, z) && blocks.free(x, y + 1, z);
    }

    private static Spot middle(Spot wanted, int x, int y, int z) {
        return new Spot(wanted.world(), x + 0.5, y, z + 0.5);
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
