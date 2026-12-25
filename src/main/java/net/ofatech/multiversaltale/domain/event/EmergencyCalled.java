package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A player's call for help was heard by somebody. */
public record EmergencyCalled(PlayerId player) implements DomainEvent {}
