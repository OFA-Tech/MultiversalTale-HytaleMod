package net.ofatech.multiversaltale.domain.model.room;

/**
 * The air around a player is running out.
 *
 * @param open because there is a hole, and not because the machine is off or gone
 */
public record RoomEnd(boolean open, int secondsLeft) {}
