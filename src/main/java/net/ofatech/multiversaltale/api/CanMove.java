package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * Whether a player can still move by themselves in space, for example with a flying race, a power or a jetpack. Offer it
 * through ControlCore's links. Such a player is not stranded, so they cannot give up. One yes is enough, and a provider
 * that fails counts as no answer. Called once a second for each floating player, on their world's thread.
 */
@FunctionalInterface
public interface CanMove {

    boolean canMove(PlayerId player);
}
