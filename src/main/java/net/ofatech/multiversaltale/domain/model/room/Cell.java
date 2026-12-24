package net.ofatech.multiversaltale.domain.model.room;

/** The position of one block. */
public record Cell(int x, int y, int z) {

    public Cell next(Side side) {
        return new Cell(x + side.x, y + side.y, z + side.z);
    }

    public Area area() {
        return new Area(x >> Area.BITS, y >> Area.BITS, z >> Area.BITS);
    }
}
