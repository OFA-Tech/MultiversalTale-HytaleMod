package net.ofatech.multiversaltale.domain.ports.game;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Hytale's spectator mode as the game gives it to us. */
public interface GhostBodies {

    /**
     * Handles a death on its world thread. True from {@code becomesGhost} requests ghost mode.
     * Call {@code noteWorldDeath} instead for a world that sets its own mode on death.
     */
    void onDeath(Predicate<Death> becomesGhost, Consumer<Death> entered, Consumer<Death> noteWorldDeath);

    /** Called once a second for each ghost, on the thread of its world. */
    void everySecond(Consumer<Ghost> turn);

    /** A player who joins and was a ghost when they left is put back into it. */
    void atJoin(Predicate<PlayerId> wasGhost);

    /** Told when a ghost is not in the mode: it could not be put there, or something else took it out. */
    void onLost(Consumer<PlayerId> lost);

    /**
     * Ends this player's ghost through Hytale's own respawn. From any thread.
     *
     * @param out run once they are out of the mode, never if they are not taken out
     * @return false if they were not: none, gone, or the game refused
     */
    CompletableFuture<Boolean> revive(PlayerId player, Runnable out);

    /** Can be asked from any thread. */
    boolean online(PlayerId player);

    /** Takes every online ghost out of the mode without a respawn; they are put back at their next join. */
    void release();

    record Death(PlayerId player, Spot at, boolean byPlayer, UUID creature) {}

    interface Ghost {

        PlayerId player();

        Spot at();

        void moveTo(Spot spot);

        /** As {@link GhostBodies#revive}. */
        void revive(Runnable out);
    }
}
