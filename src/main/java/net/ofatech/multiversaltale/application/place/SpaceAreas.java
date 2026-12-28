package net.ofatech.multiversaltale.application.place;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayouts;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The areas of open space as this server has them. */
public final class SpaceAreas {

    private final Places places;
    private final Movers movers;
    private final SpaceLayouts layouts;

    private final WorldClocks clocks;
    private final Log log;

    private volatile OpenSpace space;
    private volatile SpaceLayout layout;
    private volatile boolean turning;

    public SpaceAreas(Places places, Movers movers, SpaceLayouts layouts, WorldClocks clocks, Log log) {
        this.log = log;
        this.clocks = clocks;
        this.places = places;
        this.movers = movers;
        this.layouts = layouts;
    }

    /** Which areas there are does not depend on how the sky turns, so they are there with its switches off too. */
    private static final SkyRules STANDARD = new SkyRules(Month.REAL, false, OptionalInt.empty(), EclipseRate.REAL);

    /** Once every mod has added its bodies. A body added later has no area until the next start. */
    void build(Optional<SkyRules> rules) {
        // shortcut: the year length is the one at the start; the motion wiring reads it anew.
        turning = rules.isPresent();
        places.get(Stations.OPEN_SPACE).ifPresent(open -> {
            OpenSpace all = OpenSpace.of(
                    places.bodies(),
                    places.all().stream().map(PlaceSheet::id).collect(Collectors.toSet()),
                    rules.orElse(STANDARD));
            layout = layouts.lay(open.worldName(), all);
            space = all.within(layout::room);
            all.darkStars().forEach((star, why) -> log.warn("The star " + star + " gives no light: " + why));
        });
    }

    boolean stationFits(int spot) {
        SpaceLayout now = layout;
        return now == null || now.free(StationGrid.x(spot), StationGrid.z(spot), OpenSpace.STATION);
    }

    /**
     * A move inside open space, to the same logical spot in another area.
     *
     * @param turn radians by which speed and view turn with the area's blocks
     * @param stand the spot they were in is gone, so nothing is kept of their speed
     */
    record Step(Spot to, double turn, boolean stand, Kind kind) {

        enum Kind {
            /** Move them; nothing about how they fly changes until they are seen there. */
            MOVE,
            /** They are there. */
            ARRIVED,
            /** An earlier move did not happen; only told. */
            FAILED
        }

        Step as(Kind next) {
            return new Step(to, turn, stand, next);
        }
    }

    /** Somebody this close to where they were sent has arrived; areas are far wider apart than this. */
    private static final double ARRIVED_WITHIN = 64;

    /** Seconds after which somebody still waiting to be moved is taken not to have been. */
    private static final double MOVE_SECONDS = 2;

    /** Moves asked for and not yet seen to have happened. */
    private final Set<PlayerId> settled = ConcurrentHashMap.newKeySet();

    private final Map<PlayerId, Pending> pending = new ConcurrentHashMap<>();

    /** Each move is asked for once, so that one that fails is not tried again every tick. */
    Optional<Step> step(PlayerId player, Spot feet, double seconds) {
        Pending last = pending.get(player);
        if (last != null && near(feet, last.wanted.to())) {
            pending.remove(player);
            return Optional.of(last.wanted.as(Step.Kind.ARRIVED));
        }
        Optional<Step> back = settled.contains(player) ? Optional.empty() : outOfBody(feet);
        if (back.isEmpty()) {
            settled.add(player);
        }
        Optional<Step> wanted = back.or(() -> barred.apply(feet)).or(() -> crossing(feet));
        if (wanted.isEmpty()) {
            pending.remove(player);
            return wanted;
        }
        if (last == null) {
            pending.put(player, new Pending(wanted.get()));
            return wanted;
        }
        last.waited += seconds;
        if (last.told || last.waited < MOVE_SECONDS) {
            return Optional.empty();
        }
        last.told = true;
        return Optional.of(last.wanted.as(Step.Kind.FAILED));
    }

    /** Where somebody standing in a place that is closed to them is sent. */
    private volatile Function<Spot, Optional<Step>> barred = feet -> Optional.empty();

    void bar(Function<Spot, Optional<Step>> closed) {
        barred = closed;
    }

    /** Blocks within which a body is drawn at its real place; farther ones are drawn here, smaller. */
    private static final double DRAWN = 150;

    /** The planets and moons to draw for somebody standing here; none outside our open space. */
    List<OpenSpace.Seen> view(Spot feet) {
        return where(feet)
                .map(where -> space.seen(where.logical(), where.frame().turn(), where.day(), DRAWN))
                .orElse(List.of());
    }

    /**
     * The planets and moons to reach here: the one in the middle of this area, and any the sheet puts
     * in open space that has no area of its own. Empty outside our open space.
     */
    Optional<List<Body>> bodies(Spot feet) {
        OpenSpace now = space;
        Optional<PlaceSheet> here =
                places.in(feet.world()).filter(found -> found.id().equals(Stations.OPEN_SPACE));
        if (now == null || here.isEmpty()) {
            return Optional.empty();
        }
        List<String> areas = now.areas();
        List<Body> bodies = here.get().bodies().stream()
                .filter(body -> !areas.contains(body.place()))
                .collect(Collectors.toCollection(ArrayList::new));
        layout.local(new SpaceLayout.Block(feet.world(), new Vec(feet.x(), feet.y(), feet.z())))
                .map(SpaceLayout.Local::area)
                .filter(areas::contains)
                // Nobody lands on the Sun or a giant.
                .filter(area -> places.get(area).isPresent() || isMain(area))
                .ifPresent(area -> layout.block(area, Vec.ZERO)
                        .ifPresent(middle -> bodies.add(new Body(area, middle.at(), now.radius(area)))));
        return Optional.of(List.copyOf(bodies));
    }

    private boolean isMain(String id) {
        return places.main().filter(main -> main.id().equals(id)).isPresent();
    }

    /** The move to beside a body, for somebody standing where they may not be. */
    Optional<Step> outTo(String body) {
        OpenSpace now = space;
        if (now == null) {
            return Optional.empty();
        }
        OpenSpace.Spot beside = now.arrivalFrom(body);
        return layout.block(beside.area(), beside.local())
                .map(block -> new Step(spot(block), 0, false, Step.Kind.MOVE));
    }

    /** The station whose deck a spot is on. */
    private volatile Function<Spot, Optional<Station>> stations = feet -> Optional.empty();

    void stationsAt(Function<Spot, Optional<Station>> decks) {
        stations = decks;
    }

    /**
     * One star at a block of open space.
     *
     * @param sunlight W/m2
     * @param toSun in the blocks' directions
     * @param shaded whether the body of the area is in the way
     */
    record Ray(double sunlight, Vec toSun, boolean shaded) {}

    /**
     * What the stars do at a block of open space.
     *
     * @param sunlight W/m2 of all of them, shaded or not
     * @param rays one for each star, the Sun first
     */
    record Light(double sunlight, List<Ray> rays) {

        Vec toSun() {
            return rays.getFirst().toSun();
        }

        boolean shaded() {
            return rays.getFirst().shaded();
        }
    }

    Optional<Light> light(Spot head) {
        return where(head).map(where -> {
            List<Ray> rays = space.shines(where.area(), where.logical(), where.day()).stream()
                    .map(shine -> ray(where, shine))
                    .toList();
            return new Light(rays.stream().mapToDouble(Ray::sunlight).sum(), rays);
        });
    }

    private static Ray ray(Where where, OpenSpace.Shine shine) {
        Vec star = where.frame().local(shine.at());
        Vec way = new Vec(
                star.x() - where.local().x(), 0, star.z() - where.local().z());
        Vec toStar = way.length() > 0 ? way.times(1 / way.length()) : way;
        // A star is not in its own way, and nothing behind it is.
        boolean shaded = where.ball() > 0
                && way.length() > where.local().length()
                && new Body(where.body(), Vec.ZERO, where.ball()).shades(where.local(), toStar);
        return new Ray(shine.light(), toStar, shaded);
    }

    /** Where on the viewer's map to mark those whose own blocks would put them somewhere they are not. */
    Map<PlayerId, Spot> elsewhere(Spot viewer, Map<PlayerId, Spot> others) {
        Map<PlayerId, Spot> marked = new HashMap<>();
        where(viewer)
                .ifPresent(mine -> others.forEach((other, at) -> where(at)
                        .filter(theirs -> !sameBlocks(viewer, at))
                        .ifPresent(theirs -> {
                            Vec to = mine.frame()
                                    .local(theirs.logical())
                                    .minus(mine.frame().local(mine.logical()));
                            marked.put(
                                    other,
                                    new Spot(
                                            viewer.world(),
                                            viewer.x() + to.x(),
                                            viewer.y() + to.y(),
                                            viewer.z() + to.z()));
                        })));
        return marked;
    }

    private boolean sameBlocks(Spot one, Spot other) {
        Optional<String> area = area(one);
        return area.equals(area(other))
                && (!area.equals(Optional.of(OpenSpace.STATIONS))
                        || stations.apply(one)
                                .map(Station::id)
                                .equals(stations.apply(other).map(Station::id)));
    }

    private Optional<String> area(Spot at) {
        return layout.local(new SpaceLayout.Block(at.world(), new Vec(at.x(), at.y(), at.z())))
                .map(SpaceLayout.Local::area);
    }

    /**
     * The real place a block of open space stands for.
     *
     * @param body the body it is by; empty out in deep space
     * @param km from the Sun
     */
    record Real(String body, Vec km) {}

    Optional<Real> real(Spot feet) {
        return where(feet)
                .flatMap(where ->
                        space.km(where.area(), where.logical(), where.day()).map(km -> new Real(where.body(), km)));
    }

    /**
     * @param area the area the logical spot is measured in
     * @param ball radius of a body in the middle of these blocks, or 0
     */
    private record Where(
            String area, String body, double ball, OpenSpace.Frame frame, Vec local, Vec logical, double day) {}

    private Optional<Where> where(Spot feet) {
        OpenSpace now = space;
        if (now == null
                || places.in(feet.world())
                        .filter(found -> found.id().equals(Stations.OPEN_SPACE))
                        .isEmpty()) {
            return Optional.empty();
        }
        // With the sky left to Hytale nobody knows where the areas are to each other.
        Optional<LocalDateTime> time = turning ? clocks.mainTime() : Optional.empty();
        Optional<SpaceLayout.Local> local =
                layout.local(new SpaceLayout.Block(feet.world(), new Vec(feet.x(), feet.y(), feet.z())));
        if (time.isEmpty() || local.isEmpty()) {
            return Optional.empty();
        }
        double day = SkyModel.days(time.get());
        String area = local.get().area();
        Vec at = local.get().at();
        if (area.equals(OpenSpace.STATIONS)) {
            return stations.apply(feet).flatMap(station -> beside(now, station, at, day));
        }
        OpenSpace.Frame frame = now.frame(area, day);
        double ball = area.equals(OpenSpace.DEEP) ? 0 : now.radius(area);
        return Optional.of(new Where(area, area, ball, frame, at, frame.logical(at), day));
    }

    /** A station's deck is where the station is: beside its body, where it stays, or in its lane round the Sun. */
    private static Optional<Where> beside(OpenSpace now, Station station, Vec local, double day) {
        Optional<Vec> logical;
        String body;
        String scale;
        if (station.still().isPresent()) {
            logical = station.still();
            body = OpenSpace.DEEP;
            scale = OpenSpace.DEEP;
        } else if (station.lane().isPresent()) {
            logical = inLane(now, station, day);
            body = Positions.SUN;
            scale = OpenSpace.DEEP;
        } else {
            String link = station.link();
            logical = now.stationSpot(link, day);
            body = link;
            // Blocks do not turn here, and the deck is its own middle.
            scale = now.scaleAround(link);
        }
        return logical.map(spot -> new Where(scale, body, 0, new OpenSpace.Frame(spot, 0), Vec.ZERO, spot, day));
    }

    /** Where a station with a lane is: a micro-planet in it, or the station following one, beside it. */
    static Optional<Vec> inLane(OpenSpace now, Station station, double day) {
        Vec apart = station.microPlanet() ? Vec.ZERO : new Vec(OpenSpace.STATION, 0, 0);
        return now.laneSpot(station.lane(), station.laneKm(), day).map(spot -> spot.plus(apart));
    }

    /** The day bodies are moved by; empty while the sky is left to Hytale, when nobody knows where they are. */
    Optional<Double> day() {
        return turning ? clocks.mainTime().map(SkyModel::days) : Optional.empty();
    }

    Optional<OpenSpace> space() {
        return Optional.ofNullable(space);
    }

    void forget(PlayerId player) {
        pending.remove(player);
        settled.remove(player);
    }

    /** Somebody who comes back where a body has moved to since they left is stood beside it. */
    private Optional<Step> outOfBody(Spot feet) {
        OpenSpace now = space;
        Optional<Double> day = day();
        if (now == null
                || day.isEmpty()
                || places.in(feet.world())
                        .filter(found -> found.id().equals(Stations.OPEN_SPACE))
                        .isEmpty()) {
            return Optional.empty();
        }
        return layout.local(new SpaceLayout.Block(feet.world(), new Vec(feet.x(), feet.y(), feet.z())))
                .filter(here -> !here.area().equals(OpenSpace.STATIONS)
                        && now.instead(Optional.of(here.area())).isEmpty())
                .flatMap(here -> now.covering(now.frame(here.area(), day.get()).logical(here.at()), day.get()))
                .flatMap(this::outTo)
                .map(step -> new Step(step.to(), 0, true, Step.Kind.MOVE));
    }

    // shortcut: an area is left from just inside its edge; whoever jumps far past it is where no area is, or in the
    // stations' land. Station positions, when built, give that land its own edges.
    Optional<Step> crossing(Spot feet) {
        OpenSpace now = space;
        if (now == null
                || places.in(feet.world())
                        .filter(found -> found.id().equals(Stations.OPEN_SPACE))
                        .isEmpty()) {
            return Optional.empty();
        }
        Optional<SpaceLayout.Local> local =
                layout.local(new SpaceLayout.Block(feet.world(), new Vec(feet.x(), feet.y(), feet.z())));
        Optional<OpenSpace.Spot> instead = now.instead(local.map(SpaceLayout.Local::area));
        if (instead.isPresent()) {
            return layout.block(instead.get().area(), instead.get().local())
                    .map(block -> new Step(spot(block), 0, true, Step.Kind.MOVE));
        }
        SpaceLayout.Local here = local.orElseThrow();
        Optional<LocalDateTime> time = turning ? clocks.mainTime() : Optional.empty();
        // With the sky left to Hytale nobody knows where the areas are to each other.
        if (here.area().equals(OpenSpace.STATIONS) || time.isEmpty()) {
            return Optional.empty();
        }
        double day = SkyModel.days(time.get());
        OpenSpace.Frame from = now.frame(here.area(), day);
        Vec logical = from.logical(here.at());
        String next = now.areaOf(logical, day, here.area());
        if (next.equals(here.area())) {
            return Optional.empty();
        }
        OpenSpace.Frame to = now.frame(next, day);
        return layout.block(next, to.local(logical))
                .map(block -> new Step(spot(block), from.turn() - to.turn(), false, Step.Kind.MOVE));
    }

    private static Spot spot(SpaceLayout.Block block) {
        return new Spot(
                block.world(), block.at().x(), block.at().y(), block.at().z());
    }

    private static boolean near(Spot one, Spot other) {
        return one.world().equals(other.world())
                && Math.hypot(one.x() - other.x(), one.z() - other.z()) <= ARRIVED_WITHIN;
    }

    private static final class Pending {
        private final Step wanted;

        private Pending(Step wanted) {
            this.wanted = wanted;
        }

        private double waited;
        private boolean told;
    }

    /** Where somebody coming from this world arrives in our open space; empty while there are no areas. */
    Optional<Spot> arrival(String from) {
        OpenSpace now = space;
        if (now == null) {
            return Optional.empty();
        }
        OpenSpace.Spot beside =
                now.arrivalFrom(places.in(from).map(PlaceSheet::id).orElse(Positions.EARTH));
        return layout.block(beside.area(), beside.local()).map(SpaceAreas::spot);
    }

    /**
     * The body a new station of this player goes with: the nearest one, which on a surface is that body and in a world
     * that is no place the Earth.
     *
     * @param stationAt the body of the station whose deck a spot is on; the station is where its owner is
     */
    String linkFor(PlayerId player, Function<Spot, Optional<String>> stationAt) {
        Optional<Spot> feet = movers.feet(player);
        if (feet.isEmpty()) {
            return OpenSpace.HOME;
        }
        Spot at = feet.get();
        OpenSpace now = space;
        Optional<PlaceSheet> place = places.in(at.world());
        if (place.filter(found -> found.id().equals(Stations.OPEN_SPACE)).isPresent()) {
            return stationAt
                    .apply(at)
                    .or(() -> Optional.ofNullable(now).flatMap(found -> nearest(found, at)))
                    .orElse(OpenSpace.HOME);
        }
        String body = place.map(PlaceSheet::id).orElse(Positions.EARTH);
        return now != null && now.linkable(body) ? body : OpenSpace.HOME;
    }

    private Optional<String> nearest(OpenSpace now, Spot at) {
        return layout.local(new SpaceLayout.Block(at.world(), new Vec(at.x(), at.y(), at.z())))
                .filter(local -> !local.area().equals(OpenSpace.STATIONS))
                .flatMap(local -> {
                    Optional<LocalDateTime> time = turning ? clocks.mainTime() : Optional.empty();
                    // With the sky left to Hytale no body has a time of day to be anywhere at: the area's own it is.
                    if (time.isEmpty()) {
                        return Optional.of(local.area()).filter(now.areas()::contains);
                    }
                    double day = SkyModel.days(time.get());
                    return now.nearest(now.frame(local.area(), day).logical(local.at()), day);
                });
    }
}
