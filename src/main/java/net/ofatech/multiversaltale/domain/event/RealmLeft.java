package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A player is back in the normal layer. */
public record RealmLeft(PlayerId player, String realm) implements DomainEvent {}
