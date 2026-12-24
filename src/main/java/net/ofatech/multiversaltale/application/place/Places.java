package net.ofatech.multiversaltale.application.place;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;

/** The places of this server, by the name of their world. */
public final class Places {

    private final PlaceSource source;
    private volatile Map<String, PlaceSheet> byWorld = Map.of();
    private volatile Map<String, SkyBody> bodies = Map.of();

    public Places(PlaceSource source) {
        this.source = source;
        reload();
    }

    /** Reads all sheets again. Worlds that are already open keep their ground and sky. */
    public PlaceCatalog reload() {
        PlaceCatalog now = source.load();
        byWorld = now.places().stream().collect(Collectors.toUnmodifiableMap(PlaceSheet::worldName, place -> place));
        bodies = now.sky().stream().collect(Collectors.toUnmodifiableMap(SkyBody::id, body -> body));
        return now;
    }

    public Collection<PlaceSheet> all() {
        return byWorld.values();
    }

    public Optional<PlaceSheet> get(String id) {
        return byWorld.values().stream().filter(place -> place.id().equals(id)).findFirst();
    }

    /** The sun, planet or moon with this id. */
    public Optional<SkyBody> body(String id) {
        return Optional.ofNullable(bodies.get(id));
    }

    /** Empty in worlds that are not a place of ours. */
    public Optional<PlaceSheet> in(String world) {
        return Optional.ofNullable(byWorld.get(world));
    }
}
