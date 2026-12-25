package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyStage;

public record SkyEventEnded(String world, SkyEvent event, SkyStage.Reason why) implements DomainEvent {}
