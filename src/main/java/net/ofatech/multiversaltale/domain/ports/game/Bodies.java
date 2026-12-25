package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;

@FunctionalInterface
public interface Bodies {

    /** @param turn called for every player, dead ones too, on the thread of the world they are in */
    void everySecond(Consumer<LivingBody> turn);

    /** The player left: what is only kept to not log the same failure again can go. */
    default void forget(PlayerId player) {}

    /** Told of each player who was dead and no longer is, on the thread of their world. */
    default void onRevived(Consumer<PlayerId> revived) {}
}
