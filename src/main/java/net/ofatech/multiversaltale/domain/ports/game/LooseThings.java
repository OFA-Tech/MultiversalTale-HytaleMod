package net.ofatech.multiversaltale.domain.ports.game;

import java.util.UUID;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/** What moves in a world and is not a player. */
@FunctionalInterface
public interface LooseThings {

    void everyTick(Turn turn);

    @FunctionalInterface
    interface Turn {

        /** @return called for every thing in the world this tick, on the world's thread */
        Consumer<Thing> tick(String world);
    }

    /** A thing during one tick. Not to be kept after it. Speeds are in blocks/s. */
    interface Thing {

        enum Kind {
            ITEM,
            SHOT,
            CREATURE
        }

        UUID id();

        Kind kind();

        Spot at();

        Vec speed();

        /** Whether the game has the land there loaded. */
        boolean loaded(Spot to);

        /** @param turn radians by which its view turns */
        void move(Spot to, double turn, Vec speed);

        /** Kept where it is, standing still. */
        void hold(Spot at);

        void remove();

        /** An item: its timer to disappear is moved to at least this far ahead, never taken off. */
        void lastAtLeast(double seconds);
    }
}
