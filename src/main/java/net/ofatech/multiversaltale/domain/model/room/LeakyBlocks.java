package net.ofatech.multiversaltale.domain.model.room;

import java.util.Arrays;
import java.util.Set;

/**
 * Blocks that collide like a wall and still let air through.
 *
 * @param added ids of blocks that leak besides Hytale's own
 */
public record LeakyBlocks(Set<String> added) {

    /** Words in the ids of Hytale's blocks. Its stone walls have the shape of a fence, so the shape cannot tell. */
    private static final Set<String> WORDS = Set.of("Fence", "Bars", "Cage", "Ladder", "Leaves");

    /** @param block the id of the block itself, not of one of its states */
    public boolean leaks(String block) {
        return added.contains(block) || Arrays.stream(block.split("_")).anyMatch(WORDS::contains);
    }
}
