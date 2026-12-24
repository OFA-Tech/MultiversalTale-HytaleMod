package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.room.Cell;

/** A full room has a hole. Its air lasts a few more seconds. Published on the thread of its world. */
public record RoomOpened(String world, Cell machine) implements DomainEvent {}
