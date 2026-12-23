package net.ofatech.hytaletemplate.domain.event;

import net.ofatech.hytaletemplate.domain.model.PlayerInfo;

/** A player disconnected. */
public record PlayerLeft(PlayerInfo player) implements DomainEvent {}
