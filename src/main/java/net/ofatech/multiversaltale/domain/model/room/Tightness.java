package net.ofatech.multiversaltale.domain.model.room;

import java.util.function.Supplier;

/** Whether a block keeps air in. */
public enum Tightness {
    /** The whole block does, whatever its shape. */
    YES,
    /** It lets air through, whatever its shape. */
    NO,
    /** As far as its shape closes the way. */
    BY_SHAPE;

    /** @param noMaterial the game lets things walk through the block; its hitbox is only asked when it counts */
    public BlockShape shape(boolean noMaterial, Supplier<BlockShape> hitbox) {
        if (this == YES) {
            return BlockShape.FULL;
        }
        return this == NO || noMaterial ? BlockShape.EMPTY : hitbox.get();
    }
}
