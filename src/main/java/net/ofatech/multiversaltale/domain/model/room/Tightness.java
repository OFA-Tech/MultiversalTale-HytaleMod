package net.ofatech.multiversaltale.domain.model.room;

/** Whether a block keeps air in. */
public enum Tightness {
    /** The whole block does, whatever its shape. */
    YES,
    /** It lets air through, whatever its shape. */
    NO,
    /** As far as its shape closes the way. */
    BY_SHAPE
}
