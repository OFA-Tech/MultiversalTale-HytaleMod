package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.room.Cell;

/**
 * An Air Maker gives no air any more. Another one may still fill the same room, so ask {@code rooms().at}.
 * Published on the thread of its world.
 */
public record RoomEmptied(String world, Cell machine) implements DomainEvent {}
