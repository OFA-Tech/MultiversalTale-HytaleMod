package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Rating;

/** How other mods say a player stands up to a danger. A mod that fails says nothing. */
@FunctionalInterface
public interface DangerRatings {

    /** Normal if nobody says anything. */
    Rating rating(PlayerId player, String danger);

    /** Tells the one who rated a player stronger how strong the danger is on them right now, from 0 to 1. */
    default void exposed(PlayerId player, String danger, double strength) {}
}
