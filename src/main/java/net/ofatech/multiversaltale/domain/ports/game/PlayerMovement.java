package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Speed and jump belong to ControlCore; we only ask. */
public interface PlayerMovement {

    /** Whether an admin holds the player in place, which wins over every movement of ours. */
    boolean frozen(PlayerId player);

    /** Our factor on the player's jump, beside the admin's and other mods'; 1 takes it away. */
    void jump(PlayerId player, double factor);
}
