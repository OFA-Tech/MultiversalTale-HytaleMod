package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * Turns a spot of an open-space area into blocks and back. This is all that knows how the areas are laid out in worlds,
 * so another layout changes only its implementation.
 */
public interface SpaceLayout {

    /** Empty when the area has no place, so there is nowhere to put anybody. */
    Optional<Block> block(String area, Vec local);

    /** Empty when the block belongs to no area. */
    Optional<Local> local(Block block);

    /** How wide, as a radius, an area can ever be; 0 when it has no place at all. */
    double room(String area);

    /** Whether a circle of the station grid stays clear of every area and within the grid's end. */
    boolean free(double x, double z, double radius);

    record Block(String world, Vec at) {}

    record Local(String area, Vec at) {}
}
