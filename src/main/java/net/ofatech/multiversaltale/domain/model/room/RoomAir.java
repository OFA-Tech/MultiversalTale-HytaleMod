package net.ofatech.multiversaltale.domain.model.room;

/** What the machines say about one spot. */
public enum RoomAir {
    /** No room holds air here. */
    NONE,
    /** There was a room with air nearby, and it has not been searched since it was loaded. */
    UNSURE,
    FULL
}
