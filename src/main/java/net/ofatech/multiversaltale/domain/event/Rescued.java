package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Another player first gave this one air, or took hold of them, while they were calling or passed out. */
public record Rescued(PlayerId player, PlayerId by) implements DomainEvent {}
