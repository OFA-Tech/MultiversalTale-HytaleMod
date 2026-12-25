package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** A danger stopped showing on a player. None comes for one who left. */
public record DangerEnded(PlayerId player, String danger) implements DomainEvent {}
