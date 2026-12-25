package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A station was closed. Its blocks and claim stay. */
public record StationClosed(String station, PlayerId owner) implements DomainEvent {}
