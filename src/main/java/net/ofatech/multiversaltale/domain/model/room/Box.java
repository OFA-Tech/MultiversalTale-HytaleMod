package net.ofatech.multiversaltale.domain.model.room;

/** A solid part of a block, measured from the block's lowest corner. It may reach outside the block. */
public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {

    /** The same part, seen from a block that lies this far away from the one it was measured from. */
    public Box from(int x, int y, int z) {
        return new Box(minX - x, minY - y, minZ - z, maxX - x, maxY - y, maxZ - z);
    }
}
