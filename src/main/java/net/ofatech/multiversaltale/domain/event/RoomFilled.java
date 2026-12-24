package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.room.Cell;

/** The room of an Air Maker is full now. Published on the thread of its world. */
public record RoomFilled(String world, Cell machine) implements DomainEvent {}
