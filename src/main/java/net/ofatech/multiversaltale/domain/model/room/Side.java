package net.ofatech.multiversaltale.domain.model.room;

/** The six sides of a block. */
public enum Side {
    WEST(-1, 0, 0),
    EAST(1, 0, 0),
    DOWN(0, -1, 0),
    UP(0, 1, 0),
    NORTH(0, 0, -1),
    SOUTH(0, 0, 1);

    public final int x;
    public final int y;
    public final int z;

    Side(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Side opposite() {
        return values()[ordinal() ^ 1];
    }
}
