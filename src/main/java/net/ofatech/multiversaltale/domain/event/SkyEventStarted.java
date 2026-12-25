package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;

public record SkyEventStarted(String world, SkyEvent event, boolean byHand) implements DomainEvent {}
