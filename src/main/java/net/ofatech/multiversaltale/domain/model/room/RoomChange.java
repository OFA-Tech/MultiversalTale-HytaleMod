package net.ofatech.multiversaltale.domain.model.room;

/**
 * A machine is doing something else now, or has something new to save.
 *
 * @param gone the machine was broken and its last air has run out
 */
public record RoomChange(String world, Cell machine, RoomState before, RoomState now, SavedRoom saved, boolean gone) {}
