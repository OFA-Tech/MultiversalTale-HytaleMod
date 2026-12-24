package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Draws the Places page. */
@FunctionalInterface
public interface PlacesDisplay {

    void open(PlayerId player, PlacesScreen screen);
}
