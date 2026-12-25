package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A danger began to show on a player. */
public record DangerStarted(PlayerId player, String danger) implements DomainEvent {}
