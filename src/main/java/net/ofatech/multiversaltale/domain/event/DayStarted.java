package net.ofatech.multiversaltale.domain.event;

/** The sun came up in the main world or in a place. */
public record DayStarted(String world) implements DomainEvent {}
