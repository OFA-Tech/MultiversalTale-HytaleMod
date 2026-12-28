package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.SpaceState;

/** Players out in space. Can be called from any thread. Your mod decides who may
 * use it: no permission is checked. The rules of range, gas and fights still hold. */
public interface SpaceApi {

    enum To {
        GROUP,
        NEAR
    }

    SpaceState state(PlayerId player);

    /** @return whether somebody heard the call */
    boolean call(PlayerId player, To to);

    /** @return what to tell the player, in their language; empty once they are on their way */
    String returnHome(PlayerId player);

    /**
     * Does not ask the player to confirm: your mod must ask them first.
     *
     * @return whether they die now; only a stranded player outside a fight does
     */
    boolean giveUp(PlayerId player);

    /** @return whether air is on its way */
    boolean shareAir(PlayerId from, PlayerId to);

    /** @return whether {@code to} is now pulled along */
    boolean pull(PlayerId from, PlayerId to);

    /**
     * Changes a floating player's speed on the next tick, without gas: for jetpacks and powers. Like the thrusters, it
     * takes nobody above 20 blocks/s.
     *
     * @param change blocks/s
     */
    void push(PlayerId player, Vec change);
}
