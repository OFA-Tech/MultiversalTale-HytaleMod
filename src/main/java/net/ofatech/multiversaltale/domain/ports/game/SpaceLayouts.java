package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.space.OpenSpace;

public interface SpaceLayouts {

    /** Lays the areas of this space out in the open-space world. */
    SpaceLayout lay(String world, OpenSpace space);
}
