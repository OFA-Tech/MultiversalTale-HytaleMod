package net.ofatech.multiversaltale.domain.model.room;

/** What a machine that gives air to a room is doing. */
public enum RoomState {
    /** Not searched yet. */
    SEARCHING,
    FULL,
    FILLING,
    OPEN,
    TOO_BIG,
    /** Open, with air for a few more seconds. */
    LEAKING,
    /** With air left or without. */
    SWITCHED_OFF,
    /** Part of the room is not loaded, so what it gave before still counts. */
    NOT_LOADED,
    /** The air is already good here. */
    NOT_NEEDED
}
