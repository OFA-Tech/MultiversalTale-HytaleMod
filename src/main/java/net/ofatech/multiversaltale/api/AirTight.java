package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.model.room.Tightness;

/**
 * Whether a block holds air, for mods whose blocks look different from how they work, such as a force field. Offer it through
 * ControlCore's links. If mods disagree, one no is enough. If one fails, our own list and the block's shape decide. Asked on
 * the thread of a world and again every few seconds, so answer from memory; rooms are searched again when an answer changes.
 */
@FunctionalInterface
public interface AirTight {

    /**
     * @param block Hytale's id of the block. An open door has another one than a closed door
     * @return {@link Tightness#BY_SHAPE} for every block that is not yours
     */
    Tightness holdsAir(String block);
}
