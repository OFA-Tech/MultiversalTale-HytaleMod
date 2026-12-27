package net.ofatech.multiversaltale.application.place;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Exposure;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Sun;
import net.ofatech.multiversaltale.domain.model.place.Surroundings;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;

/** The one answer to "how strong is each danger for this player here?". */
public final class PlaceExposure {

    private static final Exposure NONE = new Exposure(Map.of());

    private final Places places;
    private final PlaceAir air;
    private volatile PlaceSettings settings;

    public PlaceExposure(Places places, PlaceAir air) {
        this.places = places;
        this.air = air;
    }

    /** What the Sun does at a spot of open space, when its position says. */
    private volatile Function<Spot, Optional<SpaceAreas.Light>> lights = head -> Optional.empty();

    void use(Function<Spot, Optional<SpaceAreas.Light>> byPosition) {
        lights = byPosition;
    }

    void useSettings(PlaceSettings settings) {
        this.settings = settings;
    }

    public Exposure of(LivingBody body) {
        Spot head = body.head();
        Surroundings here = air.around(body.player(), head);
        // A sealed room keeps cold water out, as it keeps out the place's own cold.
        boolean inWater = coldWaterOn() && body.feetInWater() && !air.keptOut(body.player(), head);
        return places.in(head.world())
                .map(place -> {
                    Optional<SpaceAreas.Light> light = place.floating() ? lights.apply(head) : Optional.empty();
                    return light.map(found -> {
                                double shining = found.rays().stream()
                                        .filter(ray -> !ray.shaded() && !body.blockTowards(ray.toSun()))
                                        .mapToDouble(SpaceAreas.Ray::sunlight)
                                        .sum();
                                return of(
                                        place,
                                        here.pressure(),
                                        here.air(),
                                        new Fact.Known<>(found.sunlight(), "", Optional.empty(), true),
                                        shining > 0,
                                        shining,
                                        place.realmPlayersMayEnter().isPresent(),
                                        inWater);
                            })
                            .orElseGet(() -> of(
                                    place,
                                    here.pressure(),
                                    here.air(),
                                    place.sunlight(),
                                    inSun(place, head, body),
                                    place.realmPlayersMayEnter().isPresent(),
                                    inWater));
                })
                .orElse(NONE);
    }

    /** Each full block above the head halves a place's radiation, up to this many; a game rule. */
    private static final int ROOF = 4;

    /** mSv/day where the player is, after the roof; empty where the place's is unknown. */
    Optional<Double> radiationRate(LivingBody body) {
        return places.in(body.head().world())
                .flatMap(place -> place.radiation() instanceof Fact.Known<Double> known
                        ? Optional.of(known.value() * Math.pow(0.5, body.fullBlocksAbove(ROOF)))
                        : Optional.empty());
    }

    /** Whether a full room is around this spot. */
    public boolean keptOut(PlayerId player, Spot head) {
        return air.keptOut(player, head);
    }

    /** The strongest each danger gets in this place, in the sun or out of it. */
    public Exposure worst(PlaceSheet place) {
        boolean lit = place.sky().map(sky -> sky == FixedSky.DAY).orElse(true);
        return of(place, lit, false).orWorse(of(place, false, false));
    }

    private static Exposure of(PlaceSheet place, boolean inSun, boolean inWater) {
        return of(
                place,
                place.pressure(),
                Air.of(place.pressure(), place.air()),
                place.sunlight(),
                inSun,
                place.realmPlayersMayEnter().isPresent(),
                inWater);
    }

    private static Exposure of(
            PlaceSheet place,
            Fact<Double> pressure,
            Air air,
            Fact<Double> sunlight,
            boolean inSun,
            boolean realm,
            boolean inWater) {
        double shining = inSun && sunlight instanceof Fact.Known<Double> light ? light.value() : 0;
        return of(place, pressure, air, sunlight, inSun, shining, realm, inWater);
    }

    private static Exposure of(
            PlaceSheet place,
            Fact<Double> pressure,
            Air air,
            Fact<Double> sunlight,
            boolean inSun,
            double shining,
            boolean realm,
            boolean inWater) {
        Fact<Double> shade = place.temperatureMin();
        Exposure found =
                Exposure.of(pressure, air, shade, place.temperatureMax(), sunlight, place.radiation(), inSun, realm);
        // A room in open space has its pressure back, and keeps the rules of rooms. lit() replaces COLD with the
        // light's answer, so cold water is re-applied after it: light cannot undo cold water.
        if (place.floating() && Exposure.noPressure(pressure) && sunlight instanceof Fact.Known<Double> light) {
            found = found.lit(place.starlight(), light.value(), shining);
        }
        return Exposure.coldWater(found, shade, inWater);
    }

    public boolean needsGas(PlayerId player, Spot spot, PlaceSettings settings) {
        Surroundings here = air.around(player, spot);
        return settings.speed(Danger.AIR) > 0 && here.air() == Air.NOT_BREATHABLE
                || settings.speed(Danger.PRESSURE) > 0 && Exposure.noPressure(here.pressure());
    }

    /** Hytale's own sun direction at noon: the sun is always in a direction in a floating place. */
    static final Vec NOON_SUN = Sun.at(java.time.LocalDateTime.of(1, 1, 1, 12, 0));

    private static boolean inSun(PlaceSheet place, Spot spot, LivingBody body) {
        // A fixed sky decides: day is always in the sun, night never is.
        Vec head = new Vec(spot.x(), spot.y(), spot.z());
        Vec sun;
        Optional<FixedSky> sky = place.sky();
        if (sky.isPresent()) {
            sun = sky.get() == FixedSky.DAY ? NOON_SUN : null;
        } else {
            sun = body.toSun().orElse(null);
        }
        return sun != null
                && place.bodies().stream().noneMatch(planet -> planet.shades(head, sun))
                && !body.blockTowards(sun);
    }

    /** Only read the fluid when Cold water and Cold are both on. */
    private boolean coldWaterOn() {
        return settings != null && settings.coldWater() && settings.speed(Danger.COLD) > 0;
    }
}
