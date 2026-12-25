package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A lost player ended it, and dies. */
public record GaveUp(PlayerId player) implements DomainEvent {}
