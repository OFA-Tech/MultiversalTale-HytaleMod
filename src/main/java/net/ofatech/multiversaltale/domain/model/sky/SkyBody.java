package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.sciencecore.domain.science.Calculations;
import net.ofatech.sciencecore.domain.science.Unit;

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
 * @param physics values of the body as a whole, for mods; unknown where no source gives one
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
        Optional<Fact<Double>> luminosity,
        Physics physics) {

    /**
     * @param mass kg
     * @param meanTemperature K, at the surface
     * @param airMolarMass g/mol
     * @param albedo share of all sunlight that is reflected (Bond albedo), from 0 to 1
     * @param emissivity above 0, to 1
     * @param rotationPeriod earth days for one turn against the stars
     */
    public record Physics(
            Fact<Double> mass,
            Fact<Double> meanTemperature,
            Fact<Double> airMolarMass,
            Fact<Double> albedo,
            Fact<Double> emissivity,
            Fact<Double> rotationPeriod) {

        public static final Physics UNKNOWN = new Physics(none(), none(), none(), none(), none(), none());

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
            Optional<String> declaredIn,
            Optional<Fact<Double>> luminosity) {
        this(id, name, radius, axisTilt, orbit, seasons, extras, surface, declaredIn, luminosity, Physics.UNKNOWN);
    }

    /** Speed in m/s to leave the body for good from its surface; empty without a known mass and radius. */
    public Optional<Double> escapeSpeed() {
        return physics.mass() instanceof Fact.Known<Double> mass && radius instanceof Fact.Known<Double> km
                ? Optional.of(Calculations.get().gravity().escapeSpeed(mass.value(), Unit.KILOMETRE.toSi(km.value())))
                : Optional.empty();
    }

    /**
     * Speed in m/s on the orbit, as a circle of its mean distance.
     *
     * @param around the body this one goes around; empty for any other body, and without its mass or the distance
     */
    public Optional<Double> orbitSpeed(SkyBody around) {
        return orbit.filter(path -> path.around().equals(around.id)).isPresent()
                        && around.physics.mass() instanceof Fact.Known<Double> mass
                        && orbit.get().distance() instanceof Fact.Known<Double> km
                ? Optional.of(Calculations.get().orbits().circularSpeed(mass.value(), Unit.KILOMETRE.toSi(km.value())))
                : Optional.empty();
    }

    /**
     * Height in m above the surface where one turn takes as long as the body's own; empty without a known mass, radius
     * and rotation, and where that would be at or below the surface.
     */
    public Optional<Double> synchronousAltitude() {
        return physics.mass() instanceof Fact.Known<Double> mass
                        && radius instanceof Fact.Known<Double> km
                        && physics.rotationPeriod() instanceof Fact.Known<Double> days
                ? Calculations.get()
                        .orbits()
                        .synchronousAltitude(mass.value(), Unit.DAY.toSi(days.value()), Unit.KILOMETRE.toSi(km.value()))
                : Optional.empty();
    }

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
                && physics.mass() instanceof Fact.Unknown
                && radius instanceof Fact.Unknown
                && surface.gravity() instanceof Fact.Unknown
                && surface.pressure() instanceof Fact.Unknown
                && surface.coldest() instanceof Fact.Unknown
                && surface.hottest() instanceof Fact.Unknown
                && surface.dayLength() instanceof Fact.Unknown;
    }

    public SkyBody withoutOrbit() {
        return new SkyBody(
                id,
                name,
                radius,
                axisTilt,
                Optional.empty(),
                seasons,
                extras,
                surface,
                declaredIn,
                luminosity,
                physics);
    }

    public SkyBody withoutDeclaredIn() {
        return new SkyBody(
                id, name, radius, axisTilt, orbit, seasons, extras, surface, Optional.empty(), luminosity, physics);
    }
}
