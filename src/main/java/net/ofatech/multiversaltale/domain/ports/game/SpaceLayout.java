package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * Turns a spot of an open-space area into blocks and back. This is all that knows how the areas are laid out in worlds,
 * so another layout changes only its implementation.
 */
public interface SpaceLayout {

    Block block(String area, Vec local);

    Local local(Block block);

    record Block(String world, Vec at) {}

    record Local(String area, Vec at) {}
}
