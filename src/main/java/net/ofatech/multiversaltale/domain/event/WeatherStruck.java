package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Weather struck a spot: our lightning and meteors, a tornado that hit somebody, or another mod's kind. */
public record WeatherStruck(String world, String kind, Spot spot) implements DomainEvent {}
