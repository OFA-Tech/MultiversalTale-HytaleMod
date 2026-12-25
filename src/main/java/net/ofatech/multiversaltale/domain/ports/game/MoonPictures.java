package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;

/** Our own moon pictures on one player's screen. Both do nothing for a player who is gone. */
public interface MoonPictures {

    /**
     * @param bySlot the phase to draw in each of Hytale's five places
     * @throws Mismatch if the server's moon pictures do not match
     * @throws RuntimeException if they could not be sent to this player
     */
    void show(PlayerId player, Map<Integer, MoonPhase> bySlot);

    /** The server's moon pictures are not the ones ours are made for, so no send can work. */
    final class Mismatch extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public Mismatch(String message) {
            super(message);
        }
    }

    /** Gives the player Hytale's pictures back. */
    void restore(PlayerId player);
}
