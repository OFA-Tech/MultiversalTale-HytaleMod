package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** The game's question "can this player breathe here?". */
public interface Breathing {

    /**
     * Turns the game's yes into a no at these spots. A no is never turned into a yes, and players who cannot be hurt
     * keep breathing.
     *
     * @param noAir asked on the world's thread, so it must only look something up
     */
    void stopWhere(Predicate<Spot> noAir);

    /** Asks again for every player. The game itself asks only when the block or liquid at a player's head changes. */
    void askAgain();
}
