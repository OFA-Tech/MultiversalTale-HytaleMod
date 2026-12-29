package net.ofatech.multiversaltale.domain.model.space;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.sciencecore.domain.science.Calculations;
import net.ofatech.sciencecore.domain.science.Constants;
import net.ofatech.sciencecore.domain.science.Unit;

/**
 * The solar system at open-space scale: logical positions in blocks from the Sun, on one flat plane, and the areas
 * around the bodies. It knows nothing of worlds or blocks.
 */
public final class OpenSpace {

    /** The area of everything that is near no body. */
    public static final String DEEP = "";

    /** The blocks of the stations' grid, which are in no body's area. */
    public static final String STATIONS = "stations";

    /** Where somebody is put who cannot be where they were going or were. */
    public static final String HOME = "multiversaltale:moon";

    /** From the Moon's middle; used when the sheets no longer say where the Moon is. */
    private static final double HOME_ARRIVAL = 640;

    /** How near a station is to a body when the body covers it, beyond the body's own radius. */
    public static final double STATION = 112;

    /** The edge is left this much farther out than it is entered, so nobody goes back and forth. */
    private static final double EDGE = 8;

    private static final double AU_KM = Unit.ASTRONOMICAL_UNIT.to(Unit.KILOMETRE, 1);

    /** The Sun's luminosity in W, and the W/m2 it gives at 1 AU; other stars are measured against it. */
    private static final double SUN_WATTS = Constants.SUN_POWER;

    private static final double SUN_AT_AU = Constants.SUNLIGHT_AT_EARTH;

    private final Map<String, Orbit> orbits;
    private final Map<String, Double> radiiKm;
    private final Set<String> worlds;
    private final Positions positions;
    private final ToDoubleFunction<String> room;
    private final Map<String, Double> tilts;
    /** W, of each body whose sheet has the field; empty where it says the value is unknown. */
    private final Map<String, Optional<Double>> stars;
    /** Gradient of each star whose sheet knows how hot it is. */
    private final Map<String, String> tints;

    /**
     * @param radiiKm of the bodies whose sheet knows it
     * @param worlds bodies that have a surface to go to
     */
    public OpenSpace(Map<String, Orbit> orbits, Map<String, Double> radiiKm, Set<String> worlds, Positions positions) {
        this(orbits, radiiKm, worlds, positions, body -> Double.MAX_VALUE, Map.of(), Map.of(), Map.of());
    }

    private OpenSpace(
            Map<String, Orbit> orbits,
            Map<String, Double> radiiKm,
            Set<String> worlds,
            Positions positions,
            ToDoubleFunction<String> room,
            Map<String, Double> tilts,
            Map<String, Optional<Double>> stars,
            Map<String, String> tints) {
        this.tints = tints;
        this.stars = stars;
        this.room = room;
        this.tilts = tilts;
        this.orbits = orbits;
        this.radiiKm = radiiKm;
        this.worlds = worlds;
        this.positions = positions;
    }

    /** @param worlds bodies that have a surface to go to */
    public static OpenSpace of(Collection<SkyBody> sky, Set<String> worlds, SkyRules rules) {
        Map<String, Orbit> orbits = new HashMap<>();
        Map<String, Double> radii = new HashMap<>();
        Map<String, Double> tilts = new HashMap<>();
        Map<String, Optional<Double>> stars = new TreeMap<>();
        Map<String, String> tints = new HashMap<>();
        for (SkyBody body : sky) {
            body.luminosity()
                    .ifPresent(watts -> stars.put(
                            body.id(),
                            watts instanceof Fact.Known<Double> known ? Optional.of(known.value()) : Optional.empty()));
            if (body.luminosity().isPresent()
                    && body.physics().meanTemperature() instanceof Fact.Known<Double> kelvin) {
                tints.put(body.id(), StarColours.gradient(kelvin.value()));
            }
            body.orbit().ifPresent(orbit -> orbits.put(body.id(), orbit));
            if (body.radius() instanceof Fact.Known<Double> km) {
                radii.put(body.id(), km.value());
            }
            if (body.axisTilt() instanceof Fact.Known<Double> degrees) {
                tilts.put(body.id(), degrees.value());
            }
        }
        Positions positions = new Positions(new SkyModel(rules, Optional.empty()), orbits);
        return new OpenSpace(orbits, radii, worlds, positions, body -> Double.MAX_VALUE, tilts, stars, tints);
    }

    /** The same space with no area wider than the layout has room for. */
    public OpenSpace within(ToDoubleFunction<String> room) {
        return new OpenSpace(orbits, radiiKm, worlds, positions, room, tilts, stars, tints);
    }

    /**
     * @param at where the star is, logical
     * @param light W/m2 it gives, with nothing in the way
     */
    public record Shine(String star, Vec at, double light) {}

    /**
     * What each star gives at a logical spot of an area, by the real distance it stands for; the Sun first. Our Sun
     * shines also when its sheet says nothing; another star needs a known strength and a path.
     */
    public List<Shine> shines(String area, Vec logical, double day) {
        List<Shine> shines = new ArrayList<>();
        double au = au(Math.max(1, Math.hypot(logical.x(), logical.z())));
        double sun = stars.getOrDefault(Positions.SUN, Optional.empty()).orElse(SUN_WATTS);
        shines.add(new Shine(Positions.SUN, Vec.ZERO, starlight(sun, au)));
        stars.forEach((star, watts) -> {
            if (star.equals(Positions.SUN) || watts.isEmpty()) {
                return;
            }
            at(star, day)
                    .ifPresent(middle -> kmTo(area, logical, star, day).ifPresent(km -> {
                        // No nearer than its surface.
                        double away = Math.max(km, radiiKm.getOrDefault(star, 1.0)) / AU_KM;
                        shines.add(new Shine(star, middle, starlight(watts.get(), away)));
                    }));
        });
        return shines;
    }

    /** W/m2 of all the stars together at a logical spot of an area. */
    public double sunlight(String area, Vec logical, double day) {
        return shines(area, logical, day).stream().mapToDouble(Shine::light).sum();
    }

    /** Stars that light nothing, and why. */
    public Map<String, String> darkStars() {
        Map<String, String> dark = new TreeMap<>();
        stars.forEach((star, watts) -> {
            if (star.equals(Positions.SUN)) {
                return;
            }
            if (watts.isEmpty()) {
                dark.put(star, "its luminosity is unknown");
            } else if (at(star, 0).isEmpty()) {
                dark.put(star, "it has no orbit that leads to the Sun");
            }
        });
        return dark;
    }

    private static double au(double blocks) {
        return Math.pow(blocks / 75_000, 1 / 0.55);
    }

    /**
     * The real place a logical spot of an area stands for, in km from the Sun. Around a moon the blocks are as long as
     * on the moon; around a planet its surface and its moons are where they really are, and between them it is even.
     */
    public Optional<Vec> km(String area, Vec logical, double day) {
        if (area.equals(DEEP)) {
            double blocks = Math.hypot(logical.x(), logical.z());
            return Optional.of(blocks < 1 ? logical : logical.times(au(blocks) * AU_KM / blocks));
        }
        Vec offset = logical.minus(at(area, day).orElseThrow());
        double blocks = offset.length();
        return positions.of(area, day).map(real -> {
            if (blocks < 1) {
                return real;
            }
            double km = along(area, blocks);
            return real.plus(offset.times(km / blocks));
        });
    }

    private double along(String planet, double blocks) {
        TreeMap<Double, Double> known = new TreeMap<>(Map.of(0.0, 0.0));
        Double radiusKm = radiiKm.get(planet);
        if (radiusKm != null) {
            known.put(radius(planet), radiusKm);
        }
        for (String moon : moons(planet)) {
            known.put(ring(moon), ((Fact.Known<Double>) orbits.get(moon).distance()).value());
        }
        if (known.size() == 1) {
            // Nothing says how long a block is here; the Moon's.
            known.put(64.0, 1_737.4);
        }
        double low = known.floorKey(blocks);
        Double high = known.higherKey(blocks);
        if (high == null) {
            high = known.lastKey();
            low = known.lowerKey(high);
        }
        return known.get(low) + (blocks - low) * (known.get(high) - known.get(low)) / (high - low);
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
        return around.equals(Positions.SUN)
                ? 75_000 * Math.pow(km / AU_KM, 0.55)
                : 4_800 * Math.sqrt(km / Unit.METRE.to(Unit.KILOMETRE, Constants.MOON_DISTANCE));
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

    /** A lane round the Sun, midway between two neighbouring planets. */
    public record Lane(String id, double distanceKm) {}

    /**
     * The lanes offered to micro-planets: one orbit round the Sun midway between each pair of neighbouring planets,
     * left out when any planet, with its moons, comes within the station margin of it.
     */
    public List<Lane> lanes() {
        List<Map.Entry<String, Double>> planets = new ArrayList<>();
        orbits.forEach((id, orbit) -> {
            if (!id.equals(Positions.SUN)
                    && orbit.around().equals(Positions.SUN)
                    && orbit.distance() instanceof Fact.Known<Double> distance) {
                planets.add(Map.entry(id, distance.value()));
            }
        });
        planets.sort(Comparator.comparingDouble(Map.Entry::getValue));
        List<Lane> lanes = new ArrayList<>();
        for (int i = 0; i < planets.size() - 1; i++) {
            double mid = (planets.get(i).getValue() + planets.get(i + 1).getValue()) / 2;
            if (clears(planets, mid)) {
                lanes.add(new Lane(
                        planets.get(i).getKey() + "-" + planets.get(i + 1).getKey(), mid));
            }
        }
        return lanes;
    }

    /** Compared in blocks, as the bodies are placed: open space is squeezed. */
    private boolean clears(List<Map.Entry<String, Double>> planets, double laneKm) {
        double lane = blocksFrom(Positions.SUN, laneKm);
        for (var planet : planets) {
            String id = planet.getKey();
            double[] path = extremes(orbits.get(id), planet.getValue());
            double gap = Math.max(blocksFrom(Positions.SUN, path[0]) - lane, lane - blocksFrom(Positions.SUN, path[1]));
            double reach = radius(id);
            for (var moon : orbits.entrySet()) {
                if (moon.getValue().around().equals(id)
                        && moon.getValue().distance() instanceof Fact.Known<Double> km) {
                    reach = Math.max(
                            reach, blocksFrom(id, extremes(moon.getValue(), km.value())[1]) + radius(moon.getKey()));
                }
            }
            if (gap <= reach + STATION) {
                return false;
            }
        }
        return true;
    }

    /** The nearest and farthest a body on this path comes to what it goes round, km. */
    private static double[] extremes(Orbit orbit, double halfKm) {
        var orbits = Calculations.get().orbits();
        return new double[] {orbits.nearest(halfKm, orbit.oval()), orbits.farthest(halfKm, orbit.oval())};
    }

    /** Whether two distances from the Sun are so close that stations on them would meet. */
    public boolean sameLane(double km, double otherKm) {
        return Math.abs(blocksFrom(Positions.SUN, km) - blocksFrom(Positions.SUN, otherKm)) <= 2 * STATION;
    }

    /**
     * Where a micro-planet stands on this day. The distance saved when it was made always wins; the lane id only
     * stands in for a station saved without one.
     */
    public Optional<Vec> laneSpot(Optional<String> lane, OptionalDouble savedKm, double day) {
        Optional<Double> km =
                savedKm.isPresent() ? Optional.of(savedKm.getAsDouble()) : lane.flatMap(this::laneDistance);
        return km.flatMap(distance -> lanePosition(distance, day));
    }

    /** The distance from the Sun of an offered lane, empty when the lane id is not offered. */
    public Optional<Double> laneDistance(String laneId) {
        return lanes().stream()
                .filter(lane -> lane.id().equals(laneId))
                .map(Lane::distanceKm)
                .findFirst();
    }

    /**
     * Where a lane at this distance from the Sun stands on this day: a circle whose period follows the same rule as
     * the planets (Kepler, from the distance), all starting on one line at the world's first midnight.
     */
    public Optional<Vec> lanePosition(double distanceKm, double day) {
        if (!(distanceKm > 0)) {
            return Optional.empty();
        }
        // The same blocks-per-km rule as deep space; the year Positions uses for every planet.
        double blocks = blocksFrom(Positions.SUN, distanceKm);
        double periodDays = Positions.YEAR * period(distanceKm) / period(AU_KM);
        double angle = 2 * Math.PI * day / periodDays;
        return Optional.of(new Vec(Math.cos(angle), 0, Math.sin(angle)).times(blocks));
    }

    /** W/m2 of a star at this many AU: what our Sun gives at 1 AU, scaled by ScienceCore's inverse square law. */
    private static double starlight(double watts, double au) {
        // ScienceCore refuses a star that gives nothing.
        if (!(watts > 0)) {
            return 0;
        }
        double metres = Unit.ASTRONOMICAL_UNIT.to(Unit.METRE, 1);
        var light = Calculations.get().light();
        return SUN_AT_AU * light.sunlight(watts, au * metres) / light.sunlight(SUN_WATTS, metres);
    }

    /** Only the ratio of two of these is used, so the mass cancels out. */
    private static double period(double km) {
        return Calculations.get().orbits().period(km * 1000, 1);
    }

    /** The body a logical spot is inside of. */
    public Optional<String> covering(Vec spot, double day) {
        return Stream.concat(Stream.of(Positions.SUN), orbits.keySet().stream())
                .filter(body -> at(body, day)
                        .filter(middle -> spot.minus(middle).length() <= radius(body))
                        .isPresent())
                .findFirst();
    }

    /** Our Sun, or a body whose sheet gives a luminosity. No station follows one: beside it, a deck burns. */
    public boolean isStar(String body) {
        return body.equals(Positions.SUN) || stars.containsKey(body);
    }

    /** Whether a station can go with this body: not one that should have an area and has none. */
    public boolean linkable(String body) {
        return body.equals(Positions.SUN) || areas().contains(body) || isMoon(body) && !worlds.contains(body);
    }

    /** The body a station made at this logical spot goes with: the one whose surface is nearest. */
    public Optional<String> nearest(Vec spot, double day) {
        return nearestFirst(spot, day).stream().findFirst();
    }

    /** Every body a station can go with, the one whose surface is nearest to a logical spot first. */
    public List<String> nearestFirst(Vec spot, double day) {
        return Stream.concat(Stream.of(Positions.SUN), orbits.keySet().stream())
                .filter(this::linkable)
                .flatMap(body -> at(body, day).stream()
                        .map(middle -> Map.entry(body, spot.minus(middle).length() - radius(body))))
                .sorted(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .toList();
    }

    /** Where a station that goes with a body is. */
    public Optional<Vec> stationSpot(String body, double day) {
        return at(body, day).map(middle -> middle.plus(new Vec(radius(body) + STATION, 0, 0)));
    }

    /** The body with an area nearest to this spot on this day: one a player can really arrive beside. */
    public Optional<String> nearestArrivable(Vec spot, double day) {
        return nearestFirst(spot, day).stream()
                .filter(body -> areas().contains(body))
                .findFirst();
    }

    /** Real km from a logical spot of an area to where a body really is. */
    public Optional<Double> kmTo(String area, Vec logical, String body, double day) {
        return km(area, logical, day)
                .flatMap(
                        from -> positions.of(body, day).map(to -> to.minus(from).length()));
    }

    /** The Moon's diameter in km, from ScienceCore's mean radius (1 737.4 km). */
    private static final double MOON_DIAMETER_KM = 2 * Unit.METRE.to(Unit.KILOMETRE, Constants.MOON_RADIUS);

    /** In blocks. */
    public double radius(String body) {
        Double km = radiiKm.get(body);
        return km == null ? 8 : Math.max(8, 64 * Math.pow(2 * km / MOON_DIAMETER_KM, 0.7));
    }

    /** Every planet, and every moon with a surface, that the layout has room for; sorted by id. */
    public List<String> areas() {
        return orbits.keySet().stream()
                .filter(id -> !isMoon(id) || worlds.contains(id))
                .filter(id ->
                        room.applyAsDouble(id) > 0 && fits(id) && at(id, 0).isPresent())
                .sorted()
                .toList();
    }

    /** The area whose scale measures what is beside a body: its own, or its planet's for a moon without one. */
    public String scaleAround(String body) {
        List<String> areas = areas();
        if (areas.contains(body)) {
            return body;
        }
        return isMoon(body) && areas.contains(orbits.get(body).around())
                ? orbits.get(body).around()
                : DEEP;
    }

    public boolean isMoon(String body) {
        Orbit orbit = orbits.get(body);
        return orbit != null && !orbit.around().equals(Positions.SUN);
    }

    /** Whether the body's ball leaves room in its area to arrive outside it. */
    public boolean fits(String body) {
        return radius(body) < areaRadius(body) - 2 * EDGE;
    }

    public double areaRadius(String body) {
        return Math.min(room.applyAsDouble(body), wanted(body));
    }

    private double wanted(String body) {
        double own = 8 * radius(body) + 144;
        if (isMoon(body)) {
            return body.equals(HOME) ? Math.max(900, own) : own;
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
        return worlds.contains(moon) && room.applyAsDouble(moon) > 0 ? areaRadius(moon) : radius(moon) + STATION;
    }

    /** How far from the middle of its area, on the side away from the parent, somebody arrives; empty without one. */
    public OptionalDouble arrival(String body) {
        if (!areas().contains(body)) {
            return OptionalDouble.empty();
        }
        double out = 8 * radius(body) + 128;
        // Nearest ring first, so stepping past one can only reach a later one.
        for (String moon : moons(body)) {
            if (Math.abs(out - ring(moon)) <= reach(moon)) {
                out = ring(moon) + reach(moon) + 1;
            }
        }
        return OptionalDouble.of(Math.min(out, areaRadius(body) - 2 * EDGE));
    }

    /** Beside the body somebody comes from, or beside the Moon when that has no area. */
    public Spot arrivalFrom(String body) {
        String area = arrival(body).isPresent() ? body : HOME;
        return new Spot(area, new Vec(arrival(area).orElse(HOME_ARRIVAL), 0, 0));
    }

    /**
     * Where somebody who was saved in an area is put instead, when that area is not there any more.
     *
     * @param area empty when their block belongs to none
     * @return empty when they can stay
     */
    public Optional<Spot> instead(Optional<String> area) {
        boolean there = area.filter(known -> known.equals(DEEP) || known.equals(STATIONS) || areas().contains(known))
                .isPresent();
        return there ? Optional.empty() : Optional.of(arrivalFrom(HOME));
    }

    /**
     * The planets and moons as they are drawn for somebody: where they are no farther than the reach, smaller the
     * farther they really are, so that each looks its size. Our Sun has no path: it stands in the logical middle,
     * where its light comes from.
     *
     * @param eye logical
     * @param turn of the area the viewer is in
     */
    public List<Seen> seen(Vec eye, double turn, double day, double reach) {
        Frame blocks = new Frame(Vec.ZERO, turn);
        Stream<String> sun = radiiKm.containsKey(Positions.SUN) ? Stream.of(Positions.SUN) : Stream.empty();
        List<Look> looks = Stream.concat(sun, orbits.keySet().stream())
                .sorted()
                .flatMap(body -> (body.equals(Positions.SUN) ? Optional.of(Vec.ZERO) : at(body, day))
                        .stream().map(middle -> new Look(body, blocks.local(middle.minus(eye)), radius(body))))
                // Smaller than this is a dot that would not be sent.
                .filter(look -> look.radius() * Math.min(1, reach / look.distance()) >= 0.5)
                .sorted(Comparator.comparingDouble(Look::distance))
                .toList();
        List<Seen> seen = new ArrayList<>();
        for (int i = 0; i < looks.size(); i++) {
            Look look = looks.get(i);
            double drawn = drawn(looks, seen, i, reach);
            double scale = drawn / look.distance();
            seen.add(new Seen(
                    look.body(),
                    look.way().times(scale),
                    Math.min(look.radius() * scale, Math.max(reach, drawn)),
                    tilts.getOrDefault(look.body(), 0.0),
                    tints.getOrDefault(look.body(), "")));
        }
        return List.copyOf(seen);
    }

    /**
     * How far away to draw a body: where it is when within reach, else at the reach, and behind any nearer one it would
     * swallow. Its size on screen stays the same either way.
     */
    private static double drawn(List<Look> looks, List<Seen> nearer, int i, double reach) {
        Look look = looks.get(i);
        if (look.distance() <= reach) {
            return look.distance();
        }
        double drawn = reach;
        for (int j = 0; j < i; j++) {
            Look front = looks.get(j);
            double both = front.halfAngle() + look.halfAngle();
            // Eased in from half as far again as touching, so nothing snaps.
            double weight = Math.clamp((1.5 * both - look.angleTo(front)) / (0.5 * both), 0, 1);
            // Clear of the far side of the nearer ball.
            double behind = nearer.get(j).offset().length() * (1 + front.share()) / (1 - look.share());
            drawn = Math.max(drawn, reach + weight * (behind - reach));
        }
        return drawn;
    }

    private record Look(String body, Vec way, double radius) {

        double distance() {
            return way.length();
        }

        /** Radius over distance, held below 1 for the math. */
        double share() {
            return Math.min(0.9, radius / distance());
        }

        double halfAngle() {
            return Math.asin(share());
        }

        double angleTo(Look other) {
            double dot = way.x() * other.way.x() + way.y() * other.way.y() + way.z() * other.way.z();
            return Math.acos(Math.clamp(dot / distance() / other.distance(), -1, 1));
        }
    }

    /**
     * @param offset blocks from the viewer
     * @param radius blocks
     * @param tilt of its axis, in degrees
     * @param tint gradient of a star's colour; empty for the model's own
     */
    public record Seen(String body, Vec offset, double radius, double tilt, String tint) {

        /** Drawn in the colour its model has. */
        public Seen(String body, Vec offset, double radius, double tilt) {
            this(body, offset, radius, tilt, "");
        }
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
            double edge = areaRadius(area) - (area.equals(now) ? EDGE / 2 : EDGE);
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

    /** A spot of an area. */
    public record Spot(String area, Vec local) {}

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
