package net.ofatech.multiversaltale.domain.event;

/** The sun went down in the main world or in a place. */
public record NightStarted(String world) implements DomainEvent {}
