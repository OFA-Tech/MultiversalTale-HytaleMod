package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Hytale's spectator mode as the game gives it to us. */
public interface GhostBodies {

    /** Asked at each death the world's own rules leave to us, on the world's thread; true makes a ghost. */
    void onDeath(Predicate<Death> becomesGhost);

    /** Called once a second for each ghost, on the thread of its world. */
    void everySecond(Consumer<Ghost> turn);

    record Death(PlayerId player, Spot at, boolean byPlayer) {}

    interface Ghost {

        PlayerId player();

        Spot at();

        void moveTo(Spot spot);

        /** Ends the ghost through Hytale's own respawn. */
        void revive();
    }
}
