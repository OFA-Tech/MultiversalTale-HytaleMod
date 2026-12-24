package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Ways to move in space that come from other mods, such as a flying race or a jetpack. */
@FunctionalInterface
public interface OtherMovement {

    boolean canMove(PlayerId player);
}
