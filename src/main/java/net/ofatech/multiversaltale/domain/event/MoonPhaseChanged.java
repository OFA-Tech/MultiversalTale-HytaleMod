package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;

/** The moon that is drawn over the main world has changed. */
public record MoonPhaseChanged(MoonPhase before, MoonPhase after) implements DomainEvent {}
