package net.ofatech.multiversaltale.domain.model.space;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.Positions;

/**
 * The solar system at open-space scale: logical positions in blocks from the Sun, on one flat plane, and the areas
 * around the bodies. It knows nothing of worlds or blocks.
 */
public final class OpenSpace {

    /** The area of everything that is near no body. */
    public static final String DEEP = "";

    /** How near a station is to a body when the body covers it, beyond the body's own radius. */
    public static final double STATION = 112;

    private static final String MOON = "multiversaltale:moon";
    /** The edge is left this much farther out than it is entered, so nobody goes back and forth. */
    private static final double EDGE = 8;

    private static final double AU_KM = 149_597_870.7;

    private final Map<String, Orbit> orbits;
    private final Map<String, Double> radiiKm;
    private final Set<String> worlds;
    private final Positions positions;
    private final ToDoubleFunction<String> room;

    /**
     * @param radiiKm of the bodies whose sheet knows it
     * @param worlds bodies that have a surface to go to
     */
    public OpenSpace(Map<String, Orbit> orbits, Map<String, Double> radiiKm, Set<String> worlds, Positions positions) {
        this(orbits, radiiKm, worlds, positions, body -> Double.MAX_VALUE);
    }

    private OpenSpace(
            Map<String, Orbit> orbits,
            Map<String, Double> radiiKm,
            Set<String> worlds,
            Positions positions,
            ToDoubleFunction<String> room) {
        this.room = room;
        this.orbits = orbits;
        this.radiiKm = radiiKm;
        this.worlds = worlds;
        this.positions = positions;
    }

    /** The same space with no area wider than the layout has room for. */
    public OpenSpace within(ToDoubleFunction<String> room) {
        return new OpenSpace(orbits, radiiKm, worlds, positions, room);
    }

    /** Where a body is; empty when the sheets do not say enough. */
    public Optional<Vec> at(String body, double day) {
        Optional<Vec> km = positions.of(body, day);
        if (body.equals(Positions.SUN) || km.isEmpty()) {
            return km;
        }
        String around = orbits.get(body).around();
        Vec way = km.get().minus(positions.of(around, day).orElseThrow());
        double blocks = blocksFrom(around, way.length());
        return at(around, day).map(middle -> middle.plus(way.times(blocks / way.length())));
    }

    private static double blocksFrom(String around, double km) {
        return around.equals(Positions.SUN) ? 75_000 * Math.pow(km / AU_KM, 0.55) : 4_800 * Math.sqrt(km / 384_400);
    }

    /**
     * What can hit a station: everything for one that stays still, and only the moons of the body it is linked to for
     * one that goes with a body. That a linked one is safe from the rest is a rule; far out, their paths do cross it.
     */
    public List<String> canHit(Optional<String> link) {
        return Stream.concat(Stream.of(Positions.SUN), orbits.keySet().stream())
                .filter(body -> link.isEmpty()
                        || !body.equals(Positions.SUN)
                                && orbits.get(body).around().equals(link.get()))
                .sorted()
                .toList();
    }

    /** In blocks. */
    public double radius(String body) {
        Double km = radiiKm.get(body);
        return km == null ? 8 : Math.max(8, 64 * Math.pow(2 * km / 3_475, 0.7));
    }

    /** Every planet, and every moon with a surface; sorted by id. */
    public List<String> areas() {
        return orbits.keySet().stream()
                .filter(id -> !isMoon(id) || worlds.contains(id))
                .filter(id -> at(id, 0).isPresent())
                .sorted()
                .toList();
    }

    public boolean isMoon(String body) {
        Orbit orbit = orbits.get(body);
        return orbit != null && !orbit.around().equals(Positions.SUN);
    }

    public double areaRadius(String body) {
        return Math.min(room.applyAsDouble(body), wanted(body));
    }

    private double wanted(String body) {
        double own = 8 * radius(body) + 144;
        if (isMoon(body)) {
            return body.equals(MOON) ? Math.max(900, own) : own;
        }
        double reach = moons(body).stream()
                .mapToDouble(moon -> ring(moon) + reach(moon))
                .reduce(own, Math::max);
        return Math.ceil((reach + 200) / 100) * 100;
    }

    private List<String> moons(String planet) {
        return orbits.keySet().stream()
                .filter(id -> orbits.get(id).around().equals(planet) && ring(id) > 0)
                .sorted(Comparator.comparingDouble(this::ring))
                .toList();
    }

    private double ring(String moon) {
        Orbit orbit = orbits.get(moon);
        return orbit.distance() instanceof Fact.Known<Double> km ? blocksFrom(orbit.around(), km.value()) : 0;
    }

    private double reach(String moon) {
        return worlds.contains(moon) ? areaRadius(moon) : radius(moon) + STATION;
    }

    /** How far from the middle of its area, on the side away from the parent, somebody arrives. */
    public double arrival(String body) {
        double out = 8 * radius(body) + 128;
        // Nearest ring first, so stepping past one can only reach a later one.
        for (String moon : moons(body)) {
            if (Math.abs(out - ring(moon)) <= reach(moon)) {
                out = ring(moon) + reach(moon) + 1;
            }
        }
        return Math.min(out, areaRadius(body) - 2 * EDGE);
    }

    /** The area's middle and how it is turned: the parent is always toward negative x. */
    public Frame frame(String area, double day) {
        if (area.equals(DEEP)) {
            return new Frame(Vec.ZERO, 0);
        }
        Vec middle = at(area, day).orElseThrow();
        Vec toParent = at(orbits.get(area).around(), day).orElseThrow().minus(middle);
        return new Frame(middle, Math.atan2(toParent.z(), toParent.x()) - Math.PI);
    }

    /**
     * The area of a logical spot: a moon's before a planet's.
     *
     * @param now the area the thing is in, which it keeps at the edge and where two moons' areas meet
     */
    public String areaOf(Vec spot, double day, String now) {
        List<String> here = new ArrayList<>();
        for (String area : areas()) {
            double edge = areaRadius(area) - (area.equals(now) ? 0 : EDGE);
            if (spot.minus(at(area, day).orElseThrow()).length() <= edge) {
                here.add(area);
            }
        }
        Comparator<String> first = Comparator.<String, Boolean>comparing(area -> !isMoon(area))
                .thenComparing(area -> !area.equals(now))
                .thenComparingDouble(
                        area -> spot.minus(at(area, day).orElseThrow()).length());
        return here.stream().min(first).orElse(DEEP);
    }

    /**
     * @param turn radians from the logical axes to the area's
     */
    public record Frame(Vec middle, double turn) {

        public Vec local(Vec logical) {
            return turned(logical.minus(middle), -turn);
        }

        public Vec logical(Vec local) {
            return middle.plus(turned(local, turn));
        }

        private static Vec turned(Vec v, double by) {
            return new Vec(
                    v.x() * Math.cos(by) - v.z() * Math.sin(by), v.y(), v.x() * Math.sin(by) + v.z() * Math.cos(by));
        }
    }
}
