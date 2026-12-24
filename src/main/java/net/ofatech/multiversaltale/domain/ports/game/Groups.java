package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Set;
import net.ofatech.multiversaltale.domain.model.PlayerId;

@FunctionalInterface
public interface Groups {

    /** Everyone in the player's groups, online or not. May include the player. */
    Set<PlayerId> membersWith(PlayerId player);
}
