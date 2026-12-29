package net.ofatech.multiversaltale.domain.ports.place;

import java.util.List;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;

/** Where the place sheets come from. */
@FunctionalInterface
public interface PlaceSource {

    PlaceCatalog load();

    /**
     * @param fromMods sheets of other mods
     * @param off ids of places that may not load, so that their files are not reported as unknown
     * @param allModsStarted only then is a file without a place reported
     */
    default PlaceCatalog load(List<String> fromMods, Set<String> off, boolean allModsStarted) {
        return load();
    }

    /**
     * The world of this place is about to be made or loaded.
     *
     * @throws IllegalStateException if the world must not be opened now
     */
    default void freeze(String id) {}

    /** @throws IllegalArgumentException with the wrong field and the reason */
    default String idOf(String sheet) {
        throw new UnsupportedOperationException("sheets of other mods are not read here");
    }
}
