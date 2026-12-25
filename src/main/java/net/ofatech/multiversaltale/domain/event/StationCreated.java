package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A player paid for a station and it was built. */
public record StationCreated(String station, PlayerId owner) implements DomainEvent {}
