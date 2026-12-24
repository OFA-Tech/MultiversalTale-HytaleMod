package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

@FunctionalInterface
public interface Translations {

    /** The text in the player's game language, in English if that language lacks it, or else the key itself. */
    String text(PlayerId player, String key);
}
