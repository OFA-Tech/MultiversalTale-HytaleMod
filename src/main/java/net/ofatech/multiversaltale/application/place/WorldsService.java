package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.multiversaltale.api.WorldsApi;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.DangerNow;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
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
import net.ofatech.multiversaltale.domain.ports.system.Log;

@AutoService(WorldsApi.class)
public final class WorldsService implements WorldsApi {

    private static final String NO_SHEET = "there is no place sheet for this world";

    private final Places places;
    private final OwnWorlds ownWorlds;
    private final WorldClocks clocks;
    private final SkyWorlds worlds;
    private final DangerModule dangers;
    private final Log log;
    private final Failures failures = new Failures();

    public WorldsService(
            Places places, OwnWorlds ownWorlds, WorldClocks clocks, SkyWorlds worlds, DangerModule dangers, Log log) {
        this.places = places;
        this.ownWorlds = ownWorlds;
        this.clocks = clocks;
        this.worlds = worlds;
        this.dangers = dangers;
        this.log = log;
    }

    @Override
    public WorldDetails at(String world) {
        if (world == null) {
            return unknown("");
        }
        try {
            WorldDetails details = details(world);
            failures.worked("details " + world);
            return details;
        } catch (Throwable e) {
            failures.report(log, "details " + world, "The details of " + world + " could not be read", e);
            return unknown(world);
        }
    }

    @Override
    public List<SkyBody> bodies() {
        return places.bodies().stream()
                .sorted(Comparator.comparing(SkyBody::id))
                .toList();
    }

    private static WorldDetails unknown(String world) {
        Fact<Double> none = new Fact.Unknown<>("this world cannot be read now");
        return new WorldDetails(
                world,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of(),
                none,
                none,
                new Fact.Unknown<>("this world cannot be read now"),
                none,
                none,
                none,
                none,
                none,
                none);
    }

    private WorldDetails details(String world) {
        Optional<LocalDateTime> time = time(world);
        // An open world of this name that we did not make is somebody else's.
        Optional<PlaceSheet> sheet = places.in(world).filter(place -> time.isEmpty() || ownWorlds.made(world));
        Optional<Vec> toSun = time.map(t -> {
            if (sheet.isPresent()) {
                Optional<FixedSky> sky = sheet.get().sky();
                if (sky.isPresent()) {
                    return sky.get() == FixedSky.DAY
                            ? PlaceExposure.NOON_SUN
                            : Sun.at(java.time.LocalDateTime.of(t.toLocalDate(), java.time.LocalTime.MIDNIGHT));
                }
            }
            return Sun.at(t);
        });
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
                clocks.sunUp(time, sheet),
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

    /** Unknown rather than a fault of ours in the caller. */
    private Optional<LocalDateTime> time(String world) {
        try {
            Optional<LocalDateTime> time = clocks.time(world);
            failures.worked(world);
            return time;
        } catch (Throwable e) {
            failures.report(log, world, "The time of " + world + " could not be read", e);
            return Optional.empty();
        }
    }

    private static <T> Fact<T> of(Optional<PlaceSheet> sheet, Function<PlaceSheet, Fact<T>> value) {
        return sheet.map(value).orElseGet(() -> new Fact.Unknown<>(NO_SHEET));
    }

    @Override
    public Map<String, DangerNow> dangers(PlayerId player) {
        return dangers.now(player);
    }
}
