package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Finds where a player can stand, and takes them there. */
public interface Movers {

    /** Where the player's feet are. Empty while they are offline or between two worlds. */
    Optional<Spot> feet(PlayerId player);

    /** This spot, or a safe one close to it. Empty if there is none or the world is not open. */
    CompletableFuture<Optional<Spot>> near(Spot spot);

    /**
     * A safe spot where players enter this world. Empty if there is none or the world is not open.
     *
     * @param ground false in places where players float
     */
    CompletableFuture<Optional<Spot>> entrance(String world, boolean ground);

    /** The same for the server's main world. */
    CompletableFuture<Optional<Spot>> mainEntrance();

    /**
     * Asked before Hytale puts a player in a world it picked itself: when they join, and when their world is removed or
     * crashes. An empty answer leaves Hytale's pick.
     */
    void whenPlaced(Rule rule);

    interface Rule {
        CompletableFuture<Optional<Spot>> instead(PlayerId player, String pickedWorld);
    }

    /** Done once the player is in the new world. Fails if they could not be moved, or are dead. */
    CompletableFuture<Void> move(PlayerId player, Spot to);

    /** Rechecks a queued move just before submitting it to the game. */
    default CompletableFuture<Void> move(PlayerId player, Spot to, BooleanSupplier stillAllowed) {
        return stillAllowed.getAsBoolean()
                ? move(player, to)
                : CompletableFuture.failedFuture(new IllegalStateException("The move is no longer allowed"));
    }
}
