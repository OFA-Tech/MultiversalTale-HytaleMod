package net.ofatech.multiversaltale.application.place;

import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Pull;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;

/** The planets and moons that pull a player: those whose place they may travel to and whose world can open. */
public final class OpenBodies {

    private final Places places;
    private final PlaceWorlds worlds;
    private final Permissions permissions;

    public OpenBodies(Places places, PlaceWorlds worlds, Permissions permissions) {
        this.places = places;
        this.worlds = worlds;
        this.permissions = permissions;
    }

    enum Way {
        OPEN,
        NOT_ALLOWED,
        UNAVAILABLE
    }

    /** Whether the body of this place takes this player in. */
    Way way(PlayerId player, String placeId) {
        // Going home needs nobody's permission.
        if (isMain(placeId)) {
            return Way.OPEN;
        }
        Optional<PlaceSheet> place = places.get(placeId);
        if (place.isEmpty()) {
            return Way.UNAVAILABLE;
        }
        if (!Travel.mayTravel(permissions, player, placeId)) {
            return Way.NOT_ALLOWED;
        }
        return worlds.whyUnavailable(place.get()).isEmpty() ? Way.OPEN : Way.UNAVAILABLE;
    }

    /** Starts opening the world of this place, so that it is ready when they reach it. */
    void prepare(String placeId) {
        places.get(placeId).filter(place -> !worlds.isOpen(place)).ifPresent(worlds::open);
    }

    boolean ready(String placeId) {
        return isMain(placeId) || places.get(placeId).filter(worlds::isOpen).isPresent();
    }

    /** The name of the place whose body is around this spot, as a translation key. */
    Optional<String> name(List<Body> bodies, Vec centre) {
        return bodies.stream()
                .filter(body -> body.position().equals(centre))
                .findFirst()
                .flatMap(body -> sheet(body.place()))
                .map(PlaceSheet::name);
    }

    List<Pull> in(PlayerId player, List<Body> bodies) {
        return Pull.of(
                bodies,
                id -> sheet(id).filter(there -> way(player, id) == Way.OPEN).map(PlaceSheet::gravity));
    }

    private Optional<PlaceSheet> sheet(String id) {
        return isMain(id) ? places.main() : places.get(id);
    }

    private boolean isMain(String id) {
        return places.main().filter(main -> main.id().equals(id)).isPresent();
    }
}
