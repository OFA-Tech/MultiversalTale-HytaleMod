package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Another player gave this one air, or took hold of them. */
public record Rescued(PlayerId player, PlayerId by) implements DomainEvent {}
