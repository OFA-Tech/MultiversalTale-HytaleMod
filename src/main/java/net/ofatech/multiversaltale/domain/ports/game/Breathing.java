package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** The game's question "can this player breathe here?". */
public interface Breathing {

    /** @param suit {@link Suit#NONE} without one */
    record Breather(PlayerId player, Spot spot, Suit suit) {}

    /**
     * Turns the game's yes into a no at these spots. A no is never turned into a yes, and players who cannot be hurt
     * keep breathing.
     *
     * @param noAir asked on the world's thread, so it must only look something up
     */
    void stopWhere(Predicate<Breather> noAir);

    /** Asks again for every player. The game itself asks only when the block or liquid at a player's head changes. */
    void askAgain();
}
