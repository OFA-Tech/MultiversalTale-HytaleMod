package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Fact;

/**
 * A sun, planet or moon. Some are also a place to go to, with the same id.
 *
 * @param name translation key
 * @param radius km
 * @param axisTilt degrees towards the sun
 * @param seasons id of the set of seasons its sheet names
 * @param extras fields of its sheet that we do not know, as JSON text
 * @param surface shown to players and never acted on
 */
public record SkyBody(
        String id,
        String name,
        Fact<Double> radius,
        Fact<Double> axisTilt,
        Optional<Orbit> orbit,
        Optional<String> seasons,
        Map<String, String> extras,
        Surface surface) {

    /**
     * @param gravity m/s2
     * @param pressure Pa
     * @param coldest K
     * @param hottest K
     * @param dayLength earth days; a place keeps its own in its sheet
     */
    public record Surface(
            Fact<Double> gravity,
            Fact<Double> pressure,
            Fact<Double> coldest,
            Fact<Double> hottest,
            Fact<Double> dayLength) {

        public static final Surface UNKNOWN = new Surface(none(), none(), none(), none(), none());

        private static Fact<Double> none() {
            return new Fact.Unknown<>("the sheet does not say");
        }
    }

    public SkyBody(
            String id,
            String name,
            Fact<Double> radius,
            Fact<Double> axisTilt,
            Optional<Orbit> orbit,
            Optional<String> seasons) {
        this(id, name, radius, axisTilt, orbit, seasons, Map.of(), Surface.UNKNOWN);
    }

    public SkyBody withoutOrbit() {
        return new SkyBody(id, name, radius, axisTilt, Optional.empty(), seasons, extras, surface);
    }
}
