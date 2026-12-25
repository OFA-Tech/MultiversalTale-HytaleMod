package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.multiversaltale.api.WorldsApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.DangerNow;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Sun;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.place.WorldDetails;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;

@AutoService(WorldsApi.class)
public final class WorldsService implements WorldsApi {

    private static final String NO_SHEET = "there is no place sheet for this world";

    private final Places places;
    private final OwnWorlds ownWorlds;
    private final WorldClocks clocks;
    private final SkyWorlds worlds;
    private final DangerModule dangers;

    public WorldsService(
            Places places, OwnWorlds ownWorlds, WorldClocks clocks, SkyWorlds worlds, DangerModule dangers) {
        this.places = places;
        this.ownWorlds = ownWorlds;
        this.clocks = clocks;
        this.worlds = worlds;
        this.dangers = dangers;
    }

    @Override
    public WorldDetails at(String world) {
        Optional<LocalDateTime> time = clocks.time(world);
        Optional<Vec> toSun = time.map(Sun::at);
        // An open world of this name that we did not make is somebody else's.
        Optional<PlaceSheet> sheet = places.in(world).filter(place -> time.isEmpty() || ownWorlds.made(world));
        boolean main = worlds.main().filter(world::equals).isPresent();
        Optional<String> place = main ? Optional.of(SkyEvent.MAIN_WORLD) : sheet.map(PlaceSheet::id);
        Optional<PlaceSheet> values = main ? places.main() : sheet;
        Optional<String> circles =
                place.flatMap(places::body).flatMap(SkyBody::orbit).map(Orbit::around);
        List<String> moons = place.map(id -> places.bodies().stream()
                        .filter(body -> body.orbit()
                                .map(Orbit::around)
                                .filter(id::equals)
                                .isPresent())
                        .map(SkyBody::id)
                        .sorted()
                        .toList())
                .orElse(List.of());
        return new WorldDetails(
                world,
                place,
                time,
                toSun.map(sun -> sun.y() > 0),
                toSun,
                circles,
                moons,
                of(values, PlaceSheet::gravity),
                of(values, PlaceSheet::pressure),
                of(values, PlaceSheet::air),
                of(values, PlaceSheet::airDensity),
                of(values, PlaceSheet::temperatureMin),
                of(values, PlaceSheet::temperatureMax),
                of(values, PlaceSheet::sunlight),
                of(values, PlaceSheet::dayLength),
                of(values, PlaceSheet::radiation));
    }

    private static <T> Fact<T> of(Optional<PlaceSheet> sheet, Function<PlaceSheet, Fact<T>> value) {
        return sheet.map(value).orElseGet(() -> new Fact.Unknown<>(NO_SHEET));
    }

    @Override
    public Map<String, DangerNow> dangers(PlayerId player) {
        return dangers.now(player);
    }
}
