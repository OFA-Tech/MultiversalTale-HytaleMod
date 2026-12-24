package net.ofatech.multiversaltale.application.place;

import java.util.HashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;

/** The one answer to "what is the air at this spot?". Rooms that hold air will answer here first. */
public final class PlaceAir {

    private final Map<String, Air> byWorld = new HashMap<>();

    public PlaceAir(PlaceSource source) {
        for (PlaceSheet place : source.load().places()) {
            byWorld.put(place.worldName(), Air.of(place.pressure(), place.air()));
        }
    }

    /** Unknown in worlds that are not a place of ours. */
    public Air at(Spot spot) {
        return byWorld.getOrDefault(spot.world(), Air.UNKNOWN);
    }
}
