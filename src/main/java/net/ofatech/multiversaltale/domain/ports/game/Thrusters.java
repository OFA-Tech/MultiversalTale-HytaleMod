package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/** The control a player holds to push themselves through space. */
@FunctionalInterface
public interface Thrusters {

    /** @param action called for every press, on the thread of the world the player is in */
    void onPress(Consumer<Press> action);

    interface Press extends SuitWearer {

        Vec look();

        /** Whether to push against the current speed instead of where the player looks. */
        boolean brake();
    }
}
