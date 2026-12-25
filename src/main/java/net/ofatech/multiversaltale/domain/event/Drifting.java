package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A player started to float. */
public record Drifting(PlayerId player) implements DomainEvent {}
