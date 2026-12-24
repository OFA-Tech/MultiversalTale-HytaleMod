package net.ofatech.multiversaltale.application.place;

import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** The one answer to "what is the air at this spot?". Rooms that hold air will answer here first. */
public final class PlaceAir {

    private final Places places;

    public PlaceAir(Places places) {
        this.places = places;
    }

    /** Whether a suit can take in air here. Worlds that are not a place of ours are ordinary ones, with air. */
    public boolean fillsSuits(Spot spot) {
        return places.in(spot.world()).isEmpty() || at(spot) == Air.BREATHABLE;
    }

    /** Unknown in worlds that are not a place of ours. */
    public Air at(Spot spot) {
        return places.in(spot.world())
                .map(place -> Air.of(place.pressure(), place.air()))
                .orElse(Air.UNKNOWN);
    }
}
