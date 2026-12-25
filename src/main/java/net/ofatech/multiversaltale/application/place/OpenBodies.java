package net.ofatech.multiversaltale.application.place;

import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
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

    /** The name of the place whose body is around this spot, as a translation key. */
    Optional<String> name(String world, Vec centre) {
        return places.in(world)
                .flatMap(here -> here.bodies().stream()
                        .filter(body -> body.position().equals(centre))
                        .findFirst()
                        .flatMap(body -> places.get(body.place()))
                        .map(PlaceSheet::name));
    }

    List<Pull> in(PlayerId player, String world) {
        return places.in(world)
                .map(here -> Pull.of(
                        here.bodies(),
                        id -> places.get(id)
                                .filter(there -> Travel.mayTravel(permissions, player, id)
                                        && worlds.whyUnavailable(there).isEmpty())
                                .map(PlaceSheet::gravity)))
                .orElse(List.of());
    }
}
