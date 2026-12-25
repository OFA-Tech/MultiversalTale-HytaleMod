package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;

/** Our own moon pictures on one player's screen. Both do nothing for a player who is gone. */
public interface MoonPictures {

    /**
     * @param bySlot the phase to draw in each of Hytale's five places
     * @throws RuntimeException if they could not be sent, or the server's moon pictures do not match
     */
    void show(PlayerId player, Map<Integer, MoonPhase> bySlot);

    /** Gives the player Hytale's pictures back. */
    void restore(PlayerId player);
}
