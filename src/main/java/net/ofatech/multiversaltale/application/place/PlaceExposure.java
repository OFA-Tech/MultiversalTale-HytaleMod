package net.ofatech.multiversaltale.application.place;

import java.util.Map;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Exposure;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;

/** The one answer to "how strong is each danger for this player here?". */
public final class PlaceExposure {

    private static final Exposure NONE = new Exposure(Map.of());

    private final Places places;
    private final PlaceAir air;

    public PlaceExposure(Places places, PlaceAir air) {
        this.places = places;
        this.air = air;
    }

    public Exposure of(LivingBody body) {
        Spot head = body.head();
        return places.in(head.world())
                .map(place -> Exposure.of(
                        place.pressure(),
                        air.at(head),
                        place.temperatureMin(),
                        place.sunlight(),
                        place.radiation(),
                        inSun(place, head, body)))
                .orElse(NONE);
    }

    /** Whether a suit has to give air or pressure here, as far as those dangers are switched on. */
    public boolean needsGas(Spot spot, PlaceSettings settings) {
        return settings.speed(Danger.AIR) > 0 && air.at(spot) == Air.NOT_BREATHABLE
                || settings.speed(Danger.PRESSURE) > 0
                        && places.in(spot.world())
                                .filter(place -> Exposure.noPressure(place.pressure()))
                                .isPresent();
    }

    private static boolean inSun(PlaceSheet place, Spot spot, LivingBody body) {
        Vec head = new Vec(spot.x(), spot.y(), spot.z());
        return body.toSun()
                .filter(sun -> place.bodies().stream().noneMatch(planet -> planet.shades(head, sun)))
                .filter(sun -> !body.blockTowards(sun))
                .isPresent();
    }
}
