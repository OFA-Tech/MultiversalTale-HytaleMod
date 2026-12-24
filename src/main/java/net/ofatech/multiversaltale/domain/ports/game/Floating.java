package net.ofatech.multiversaltale.domain.ports.game;

/** The one way players float. Nobody knows yet which way Hytale allows, so only its implementation may know how. */
@FunctionalInterface
public interface Floating {

    /** @param turn called for every player, on the thread of the world they are in */
    void everyTick(Turn turn);

    @FunctionalInterface
    interface Turn {

        void take(FloatingBody body, double seconds);
    }
}
