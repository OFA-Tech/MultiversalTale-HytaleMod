package net.ofatech.multiversaltale.application.place;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;

/** The places of this server, by the name of their world. */
public final class Places {

    private final Map<String, PlaceSheet> byWorld = new HashMap<>();

    public Places(PlaceSource source) {
        for (PlaceSheet place : source.load().places()) {
            byWorld.put(place.worldName(), place);
        }
    }

    public Optional<PlaceSheet> get(String id) {
        return byWorld.values().stream().filter(place -> place.id().equals(id)).findFirst();
    }

    /** Empty in worlds that are not a place of ours. */
    public Optional<PlaceSheet> in(String world) {
        return Optional.ofNullable(byWorld.get(world));
    }
}
