package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * A player is not in a place any more: they went elsewhere, left the server or the place went away.
 *
 * @param place id of the place
 */
public record PlaceLeft(PlayerId player, String place) implements DomainEvent {}
