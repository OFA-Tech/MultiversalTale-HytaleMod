package net.ofatech.multiversaltale.application.place;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayouts;

/** The areas of open space as this server has them. */
public final class SpaceAreas {

    private final Places places;
    private final Movers movers;
    private final SpaceLayouts layouts;

    private volatile OpenSpace space;

    public SpaceAreas(Places places, Movers movers, SpaceLayouts layouts) {
        this.places = places;
        this.movers = movers;
        this.layouts = layouts;
    }

    /** Which areas there are does not depend on how the sky turns, so they are there with its switches off too. */
    private static final SkyRules STANDARD = new SkyRules(Month.REAL, false, OptionalInt.empty(), EclipseRate.REAL);

    /** Once every mod has added its bodies. A body added later has no area until the next start. */
    void build(Optional<SkyRules> rules) {
        places.get(Stations.OPEN_SPACE).ifPresent(open -> {
            OpenSpace all = OpenSpace.of(
                    places.bodies(),
                    places.all().stream().map(PlaceSheet::id).collect(Collectors.toSet()),
                    rules.orElse(STANDARD));
            space = all.within(layouts.lay(open.worldName(), all)::room);
        });
    }

    /**
     * The body a new station of this player goes with: the one they are on. In open space everybody still arrives at
     * the Moon, so there it is the Moon; a world that is no place counts as the Earth.
     */
    String linkFor(PlayerId player) {
        Optional<Spot> feet = movers.feet(player);
        Optional<PlaceSheet> at = feet.flatMap(spot -> places.in(spot.world()));
        String body = at.map(place -> place.floating() ? OpenSpace.HOME : place.id())
                .orElse(feet.isPresent() ? Positions.EARTH : OpenSpace.HOME);
        OpenSpace now = space;
        return now != null && now.areas().contains(body) ? body : OpenSpace.HOME;
    }
}
