package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Holds one player's sky to a fixed point of the day, without touching the world clock. */
public interface PlayerTime {

    /**
     * Show this player a fixed point of the day, {@code 0.5} being noon, whatever the world clock
     * shows. The world clock keeps running (furnaces, crops, beds keep working); only what the
     * player sees is held here. A later task can reuse it for eternal noon or midnight by passing a
     * different progress.
     *
     * @param dayProgress share of one day, 0 at midnight and 0.5 at noon
     */
    void show(PlayerId player, double dayProgress);

    /** Stop showing a fixed sky to this player; the world clock shows again. */
    void clear(PlayerId player);
}
