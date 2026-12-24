package net.ofatech.multiversaltale.domain.ports.place;

import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;

/** Where the place sheets come from. */
@FunctionalInterface
public interface PlaceSource {

    PlaceCatalog load();
}
