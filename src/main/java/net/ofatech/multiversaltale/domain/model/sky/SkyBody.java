package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Fact;

/**
 * A sun, planet or moon. Some are also a place to go to, with the same id.
 *
 * @param name translation key
 * @param radius km
 * @param axisTilt degrees towards the sun
 * @param seasons id of the set of seasons its sheet names
 */
public record SkyBody(
        String id,
        String name,
        Fact<Double> radius,
        Fact<Double> axisTilt,
        Optional<Orbit> orbit,
        Optional<String> seasons) {

    public SkyBody withoutOrbit() {
        return new SkyBody(id, name, radius, axisTilt, Optional.empty(), seasons);
    }
}
