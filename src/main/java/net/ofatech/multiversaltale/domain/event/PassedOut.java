package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A player passed out from a danger. */
public record PassedOut(PlayerId player) implements DomainEvent {}
