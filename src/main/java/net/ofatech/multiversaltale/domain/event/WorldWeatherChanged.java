package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.sky.WeatherNow;

/** The weather a whole world is made to show has changed. */
public record WorldWeatherChanged(String world, WeatherNow before, WeatherNow after) implements DomainEvent {}
