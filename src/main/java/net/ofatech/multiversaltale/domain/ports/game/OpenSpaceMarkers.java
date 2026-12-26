package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Map;
import java.util.function.BiFunction;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Marks players of open space where they really are, in place of the game's own mark for them. */
@FunctionalInterface
public interface OpenSpaceMarkers {

    /**
     * @param elsewhere from a viewer's spot and the others' in the same world: where to mark those the game would
     *     show in the wrong place; asked again and again, from any world thread
     */
    void show(BiFunction<Spot, Map<PlayerId, Spot>, Map<PlayerId, Spot>> elsewhere);
}
