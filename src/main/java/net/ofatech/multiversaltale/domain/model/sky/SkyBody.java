package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Fact;

/**
 * A sun, planet or moon, or a group that only holds others. Some are also a place to go to, with the same id.
 *
 * @param name translation key
 * @param radius km
 * @param axisTilt degrees towards the sun
 * @param seasons id of the set of seasons its sheet names
 * @param extras fields of its sheet that we do not know, as JSON text
 * @param surface shown to players and never acted on
 * @param declaredIn id its sheet names in {@code in}
 * @param luminosity W; only a star's sheet has the field, also when the value is unknown
 */
public record SkyBody(
        String id,
        String name,
        Fact<Double> radius,
        Fact<Double> axisTilt,
        Optional<Orbit> orbit,
        Optional<String> seasons,
        Map<String, String> extras,
        Surface surface,
        Optional<String> declaredIn,
        Optional<Fact<Double>> luminosity) {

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
            Optional<String> seasons,
            Map<String, String> extras,
            Surface surface,
            Optional<String> declaredIn) {
        this(id, name, radius, axisTilt, orbit, seasons, extras, surface, declaredIn, Optional.empty());
    }

    public SkyBody(
            String id,
            String name,
            Fact<Double> radius,
            Fact<Double> axisTilt,
            Optional<Orbit> orbit,
            Optional<String> seasons,
            Map<String, String> extras,
            Surface surface) {
        this(id, name, radius, axisTilt, orbit, seasons, extras, surface, Optional.empty());
    }

    public SkyBody(
            String id,
            String name,
            Fact<Double> radius,
            Fact<Double> axisTilt,
            Optional<Orbit> orbit,
            Optional<String> seasons) {
        this(id, name, radius, axisTilt, orbit, seasons, Map.of(), Surface.UNKNOWN, Optional.empty());
    }

    /** What this is in: what its sheet names, else what it goes around. Never leads back to itself. */
    public Optional<String> parent() {
        return declaredIn.or(() -> orbit.map(Orbit::around));
    }

    /** A galaxy, a star system: nothing is known of it but its name and where it is listed. */
    public boolean onlyHolds() {
        // The Sun is where distances are measured from, however little its sheet says.
        return !id.equals(Positions.SUN)
                && orbit.isEmpty()
                && luminosity.isEmpty()
                && radius instanceof Fact.Unknown
                && surface.gravity() instanceof Fact.Unknown
                && surface.pressure() instanceof Fact.Unknown
                && surface.coldest() instanceof Fact.Unknown
                && surface.hottest() instanceof Fact.Unknown
                && surface.dayLength() instanceof Fact.Unknown;
    }

    public SkyBody withoutOrbit() {
        return new SkyBody(
                id, name, radius, axisTilt, Optional.empty(), seasons, extras, surface, declaredIn, luminosity);
    }

    public SkyBody withoutDeclaredIn() {
        return new SkyBody(id, name, radius, axisTilt, orbit, seasons, extras, surface, Optional.empty(), luminosity);
    }
}
