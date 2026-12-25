package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * A player is in a place now, however they got there, also by joining in it. Told within seconds.
 *
 * @param place id of the place
 */
public record PlaceEntered(PlayerId player, String place) implements DomainEvent {}
