package net.ofatech.multiversaltale.domain.event;

/** A value of a place's sheet is not what it was. */
public record PlaceChanged(String place) implements DomainEvent {}
