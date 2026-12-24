package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerInfo;

/** A player disconnected. */
public record PlayerLeft(PlayerInfo player) implements DomainEvent {}
