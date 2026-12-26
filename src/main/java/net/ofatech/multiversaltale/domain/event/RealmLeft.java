package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A player left a hidden layer or the world of an own-land realm. */
public record RealmLeft(PlayerId player, String realm) implements DomainEvent {}
