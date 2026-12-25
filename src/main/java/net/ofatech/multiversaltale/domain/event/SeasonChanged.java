package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.sky.SeasonNow;

public record SeasonChanged(String world, SeasonNow before, SeasonNow now) implements DomainEvent {}
