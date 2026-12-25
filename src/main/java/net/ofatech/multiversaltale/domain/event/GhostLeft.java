package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A ghost is one no more: it came back, or its time was up. */
public record GhostLeft(PlayerId player) implements DomainEvent {}
