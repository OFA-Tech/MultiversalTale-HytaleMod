package net.ofatech.multiversaltale.application.place;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayouts;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;

/** The areas of open space as this server has them. */
public final class SpaceAreas {

    private final Places places;
    private final Movers movers;
    private final SpaceLayouts layouts;

    private final WorldClocks clocks;

    private volatile OpenSpace space;
    private volatile SpaceLayout layout;
    private volatile boolean turning;

    public SpaceAreas(Places places, Movers movers, SpaceLayouts layouts, WorldClocks clocks) {
        this.clocks = clocks;
        this.places = places;
        this.movers = movers;
        this.layouts = layouts;
    }

    /** Which areas there are does not depend on how the sky turns, so they are there with its switches off too. */
    private static final SkyRules STANDARD = new SkyRules(Month.REAL, false, OptionalInt.empty(), EclipseRate.REAL);

    /** Once every mod has added its bodies. A body added later has no area until the next start. */
    void build(Optional<SkyRules> rules) {
        // shortcut: the year length is the one at the start; the motion wiring reads it anew.
        turning = rules.isPresent();
        places.get(Stations.OPEN_SPACE).ifPresent(open -> {
            OpenSpace all = OpenSpace.of(
                    places.bodies(),
                    places.all().stream().map(PlaceSheet::id).collect(Collectors.toSet()),
                    rules.orElse(STANDARD));
            layout = layouts.lay(open.worldName(), all);
            space = all.within(layout::room);
        });
    }

    /** Where somebody coming from this world arrives in our open space; empty while there are no areas. */
    Optional<Spot> arrival(String from) {
        OpenSpace now = space;
        if (now == null) {
            return Optional.empty();
        }
        OpenSpace.Spot beside =
                now.arrivalFrom(places.in(from).map(PlaceSheet::id).orElse(Positions.EARTH));
        return layout.block(beside.area(), beside.local())
                .map(block -> new Spot(
                        block.world(),
                        block.at().x(),
                        block.at().y(),
                        block.at().z()));
    }

    /**
     * The body a new station of this player goes with: the nearest one, which on a surface is that body and in a world
     * that is no place the Earth.
     *
     * @param stationAt the body of the station whose deck a spot is on; the station is where its owner is
     */
    String linkFor(PlayerId player, Function<Spot, Optional<String>> stationAt) {
        Optional<Spot> feet = movers.feet(player);
        if (feet.isEmpty()) {
            return OpenSpace.HOME;
        }
        Spot at = feet.get();
        OpenSpace now = space;
        Optional<PlaceSheet> place = places.in(at.world());
        if (place.filter(found -> found.id().equals(Stations.OPEN_SPACE)).isPresent()) {
            return stationAt
                    .apply(at)
                    .or(() -> Optional.ofNullable(now).flatMap(found -> nearest(found, at)))
                    .orElse(OpenSpace.HOME);
        }
        String body = place.map(PlaceSheet::id).orElse(Positions.EARTH);
        return now != null && now.linkable(body) ? body : OpenSpace.HOME;
    }

    private Optional<String> nearest(OpenSpace now, Spot at) {
        return layout.local(new SpaceLayout.Block(at.world(), new Vec(at.x(), at.y(), at.z())))
                .filter(local -> !local.area().equals(OpenSpace.STATIONS))
                .flatMap(local -> {
                    Optional<LocalDateTime> time = turning ? clocks.mainTime() : Optional.empty();
                    // With the sky left to Hytale no body has a time of day to be anywhere at: the area's own it is.
                    if (time.isEmpty()) {
                        return Optional.of(local.area()).filter(now.areas()::contains);
                    }
                    double day = SkyModel.days(time.get());
                    return now.nearest(now.frame(local.area(), day).logical(local.at()), day);
                });
    }
}
