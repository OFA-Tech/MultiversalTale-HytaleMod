package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

@FunctionalInterface
public interface Bodies {

    /** @param turn called for every player, dead ones too, on the thread of the world they are in */
    void everySecond(Consumer<LivingBody> turn);

    /** The player left: what is only kept to not log the same failure again can go. */
    default void forget(PlayerId player) {}

    /** Told of each player who was dead and no longer is, on the thread of their world. */
    default void onRevived(Consumer<PlayerId> revived) {}

    /** Told when the player entity leaves its world's store, including cross-world moves. */
    default void onWorldLeft(Consumer<PlayerId> left) {}

    /** Only during the revival callback: the chosen landing, if it matches a saved bed in that world. */
    default Optional<Spot> ownBedLanding(PlayerId player) {
        return Optional.empty();
    }

    /** During revival: discard the breathing answer cached at the spot where the player died. */
    default void refreshRespawnBreathing(PlayerId player) {}
}
