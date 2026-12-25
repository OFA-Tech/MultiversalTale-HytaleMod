package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A station has a new owner. */
public record StationTransferred(String station, PlayerId owner) implements DomainEvent {}
