package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.Drifting;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Course;
import net.ofatech.multiversaltale.domain.model.space.Drift;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.space.WayBack;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.FloatingBody;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Players keep their speed where a place lets nothing fall. */
@AutoService(FeatureModule.class)
public final class DriftModule implements FeatureModule {

    private final Places places;
    private final Floating floating;

    /** The speed only, over a restart; the course is checked anew from where they stand. */
    private final Kept<Vec> speeds = new Kept<>(
            "drift",
            Vec.ZERO,
            speed -> speed.equals(Vec.ZERO) ? Map.of() : Map.of("x", speed.x(), "y", speed.y(), "z", speed.z()),
            found -> new Vec(found.getOrDefault("x", 0.0), found.getOrDefault("y", 0.0), found.getOrDefault("z", 0.0)));

    private Subscription leaving = () -> {};

    /** Kept while a player is offline, so logging out does not stop them. */
    private final Map<PlayerId, Flight> flights = new ConcurrentHashMap<>();

    /** Where players in a floating place last stood. */
    private final Map<PlayerId, Spot> footholds = new ConcurrentHashMap<>();

    private final OpenBodies open;

    /** With the safe return, how far from where they last stood a player may drift. */
    private static final double RETURN_AT = 16;

    /** Beyond this many radii a body is too far to land on or be told about. */
    private static final double BODY_REACH = 8;

    private static final double SETTLE_SECONDS = 2;

    private volatile BooleanSupplier safeReturn = () -> false;

    private volatile Predicate<PlayerId> frozen = player -> false;

    /** Percent of a drifter's speed lost each second; a game choice, as space has no air to slow anyone. */
    private volatile IntSupplier drag = () -> 0;

    private volatile Predicate<PlayerId> lowerStars = player -> true;

    private volatile Predicate<PlayerId> blocky = player -> false;

    /**
     * Stars all round the viewer's lower half, which the sky itself leaves black in open space. The shell is two blocks
     * times this number across its radius, so that it stands behind the planets, drawn up to 150 blocks away.
     */
    private static final OpenSpace.Seen STARS_BELOW =
            new OpenSpace.Seen("multiversaltale:lower_stars", new Vec(0, 1.6, 0), 96, 0);

    /** Seconds since a player was put back and has not stood yet. */
    private final Map<PlayerId, Double> settling = new ConcurrentHashMap<>();

    /** Where travel put a player who has not moved by themselves since. */
    private final Map<PlayerId, Spot> rested = new ConcurrentHashMap<>();

    /** What happens at a planet or moon; trips and messages belong to the places module. */
    interface Landing {

        /** Completes with whether they arrived. */
        CompletableFuture<Boolean> land(PlayerId player, String placeId);

        /** @param allowed false when the player may not travel there, true when the place is not available */
        void closed(PlayerId player, String placeId, boolean allowed);
    }

    /** Open space's areas, between which floating players are moved. */
    interface Areas {
        Optional<SpaceAreas.Step> step(PlayerId player, Spot feet, double seconds);

        void forget(PlayerId player);

        /** A move did not happen. */
        void stuck(PlayerId player);

        /** Our open space's planets and moons to reach here; empty where the sheet of the place says them. */
        default Optional<List<Body>> bodies(Spot feet) {
            return Optional.empty();
        }

        /** The planets and moons to draw for somebody standing here. */
        List<OpenSpace.Seen> view(Spot feet);
    }

    private volatile Areas areas = new Areas() {
        @Override
        public Optional<SpaceAreas.Step> step(PlayerId player, Spot feet, double seconds) {
            return Optional.empty();
        }

        @Override
        public void forget(PlayerId player) {}

        @Override
        public void stuck(PlayerId player) {}

        @Override
        public List<OpenSpace.Seen> view(Spot feet) {
            return List.of();
        }
    };

    void crossWith(Areas areas) {
        this.areas = areas;
    }

    private volatile Landing landing = new Landing() {
        @Override
        public CompletableFuture<Boolean> land(PlayerId player, String placeId) {
            return CompletableFuture.completedFuture(false);
        }

        @Override
        public void closed(PlayerId player, String placeId, boolean allowed) {}
    };

    /** Bodies that take a player in again only after they have been out of reach. */
    private final Map<PlayerId, Set<String>> shut = new ConcurrentHashMap<>();

    /** Bodies a player was already told about. */
    private final Map<PlayerId, Set<String>> told = new ConcurrentHashMap<>();

    private static final double ARRIVAL_SECONDS = 60;

    /** Blocks above the surface of a planet or moon of open space from which a player lands. Shared with
     * Travel.arrival, which keeps an arrival spot outside every body's radius plus this distance. */
    static final double LANDS_ABOVE = 16;

    /** How far behind a towed player follows, and how far behind the grip is lost. */
    private static final double TOW_GAP = 2;

    private static final double TOW_LOST = 8;

    /** Who is pulled along by whom. */
    private final Map<PlayerId, PlayerId> towed = new ConcurrentHashMap<>();

    private final Map<PlayerId, Arrival> arriving = new ConcurrentHashMap<>();

    private volatile Log log;
    private volatile BiPredicate<PlayerId, Spot> weight = (player, spot) -> false;
    private final EventPublisher events;

    /** Speed other mods add, taken up on the next tick so that the tick does not write over it. */
    private final Map<PlayerId, Vec> pushes = new ConcurrentHashMap<>();

    public DriftModule(Places places, Floating floating, OpenBodies open, EventPublisher events) {
        this.events = events;
        this.open = open;
        this.places = places;
        this.floating = floating;
    }

    void keepIn(PlayerKeep store) {
        speeds.store(store);
    }

    /** Where a station generator gives weight. */
    void stationWeight(BiPredicate<PlayerId, Spot> weight) {
        this.weight = weight;
    }

    void returnWhen(BooleanSupplier on) {
        this.safeReturn = on;
    }

    void heldBy(Predicate<PlayerId> frozen) {
        this.frozen = frozen;
    }

    void slowedBy(IntSupplier percent) {
        this.drag = percent;
    }

    void landWith(Landing landing) {
        this.landing = landing;
    }

    @Override
    public void setup(ModuleContext context) {
        floating.everyTick(this::turn);
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlayerKeep.class).ifPresent(this::keepIn);
        log = context.log();
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            returnWhen(found::safeReturn);
            slowedBy(found::driftDrag);
            lowerStars = found::lowerStarsFor;
            blocky = found::blockyBodiesFor;
        });
        context.capabilities().find(PlayerMovement.class).ifPresent(found -> heldBy(found::frozen));
        leaving = context.events().subscribe(PlayerLeft.class, event -> {
            PlayerId player = event.player().id();
            // First, so that a landing that ends meanwhile sees that they are gone.
            arriving.remove(player);
            shut.remove(player);
            told.remove(player);
            speeds.leave(player);
            pushes.remove(player);
            settling.remove(player);
            rested.remove(player);
            stopTowing(player);
            areas.forget(player);
        });
    }

    @Override
    public void shutdown() {
        leaving.close();
    }

    void saveKept() {
        speeds.save();
    }

    /** Travel put them there: they start at rest, whatever their own game still says they are doing. */
    void rest(PlayerId player, Spot at) {
        pushes.remove(player);
        steer(player, Vec.ZERO);
        speeds.put(player, Vec.ZERO);
        rested.put(player, at);
    }

    /** Where travel put them, or null once they jumped or walked away from it by themselves. */
    private Spot restedAt(PlayerId player, Spot feet) {
        Spot at = rested.get(player);
        if (at == null || !at.world().equals(feet.world())) {
            return null;
        }
        double up = feet.y() - at.y();
        if (up > 0.5 || up > -0.5 && Math.hypot(feet.x() - at.x(), feet.z() - at.z()) > 1) {
            rested.remove(player, at);
            return null;
        }
        return at;
    }

    private void turn(FloatingBody body, double seconds) {
        Spot feet = body.feet();
        List<OpenSpace.Seen> seen = areas.view(feet);
        if (!seen.isEmpty() && lowerStars.test(body.player())) {
            seen = java.util.stream.Stream.concat(seen.stream(), java.util.stream.Stream.of(STARS_BELOW))
                    .toList();
        }
        body.show(seen, blocky.test(body.player()));
        Optional<SpaceAreas.Step> step = areas.step(body.player(), feet, seconds);
        if (step.isPresent()) {
            switch (step.get().kind()) {
                case MOVE -> {
                    if (step.get().stand()) {
                        body.moveTo(step.get().to());
                        return;
                    }
                    // Flown on as before for the rest of this turn, and for good if the move does not happen.
                    body.carry(step.get().to(), step.get().turn());
                }
                case ARRIVED -> arrived(body, step.get(), feet);
                case FAILED -> areas.stuck(body.player());
            }
        }
        giveUpOnArrival(body.player(), seconds);
        boolean space = places.in(feet.world()).filter(PlaceSheet::floating).isPresent();
        if (!space) {
            shut.remove(body.player());
            told.remove(body.player());
            footholds.remove(body.player());
        }
        Spot arrival = restedAt(body.player(), feet);
        // Nobody stands below where they were put without walking there, so "on ground" is left from before.
        boolean stale = arrival != null && feet.y() < arrival.y() - 1 && body.standing();
        boolean floats = body.canFloat() || stale;
        if (space && !stale && body.standing()) {
            footholds.put(body.player(), feet);
        }
        boolean weighted = weight.test(body.player(), feet) && space;
        if (!weighted) {
            body.releaseWeight();
        }
        if (!space || !floats || weighted) {
            boolean flew = flights.remove(body.player()) != null;
            pushes.remove(body.player());
            towed.remove(body.player());
            if (flew && weighted && body.canFloat()) {
                stopTowing(body.player());
                body.brakeForWeight();
            } else if (flew) {
                body.stop();
            }
            // Not on canFloat alone: a player who just rejoined may not float yet, and keeps their speed.
            if (flew || !space) {
                speeds.put(body.player(), Vec.ZERO);
            }
            return;
        }
        if (frozen.test(body.player())) {
            // The speed stays kept, so they drift on once they are let go.
            flights.remove(body.player());
            pushes.remove(body.player());
            towed.remove(body.player());
            body.move(Vec.ZERO);
            return;
        }
        Vec position = vec(feet);
        Double waited = settling.remove(body.player());
        if (waited != null && !body.standing() && waited + seconds < SETTLE_SECONDS) {
            // Their own game still reports the old speed; floating now would send them off again.
            settling.put(body.player(), waited + seconds);
            return;
        }
        Spot foothold = footholds.get(body.player());
        Flight drifted = flights.get(body.player());
        if (safeReturn.getAsBoolean()
                && !towed.containsKey(body.player())
                && foothold != null
                && foothold.world().equals(feet.world())
                && drifted != null
                && crossedOut(vec(foothold), drifted, position, seconds)) {
            // Forgotten until they stand again, so a block that is gone does not call them back for ever.
            footholds.remove(body.player());
            flights.remove(body.player());
            pushes.remove(body.player());
            speeds.put(body.player(), Vec.ZERO);
            body.stop();
            body.moveTo(foothold);
            settling.put(body.player(), 0.0);
            return;
        }
        Flight before = flights.get(body.player());
        Vec kept = speeds.get(body.player());
        Course now = before == null
                ? new Course(kept.equals(Vec.ZERO) && arrival == null ? body.ownSpeed() : kept, position)
                : before.course().after(position, seconds);
        if (arrival != null && body.canFloat()) {
            rested.remove(body.player(), arrival);
        }
        now = now.withSpeed(body.withHits(now.speed()), position);
        Vec from = position;
        if (before != null && before.at().world().equals(feet.world())) {
            Vec last = vec(before.at());
            double fastest =
                    Math.max(before.course().speed().length(), now.speed().length());
            // Further than their speed explains is a teleport, which crosses nothing on the way.
            if (position.minus(last).length() <= fastest * seconds * 2 + 1) {
                from = last;
            }
        }
        // Asked once a second, as the design says.
        boolean ask = before == null || !before.at().world().equals(feet.world()) || before.age() + seconds >= 1;
        Optional<List<Body>> ours = areas.bodies(feet);
        List<Body> bodies = ours.orElseGet(() -> sheetBodies(feet.world()));
        double above = ours.isPresent() ? LANDS_ABOVE : 0;
        for (Body planet : bodies) {
            meet(body.player(), planet, between(from, position, planet.position()), above, ask);
        }
        Vec push = pushes.remove(body.player());
        if (push != null) {
            now = now.withSpeed(new Drift(position, now.speed()).boosted(push).speed(), position);
        }
        int percent = drag.getAsInt();
        if (percent > 0) {
            now = now.withSpeed(now.speed().times(Math.pow(1 - percent / 100.0, seconds)), position);
        }
        now = tow(body.player(), feet, now);
        // Only a body that takes them in can be in their way; the rest are flown through.
        List<Body> solid = ask
                ? bodies.stream()
                        .filter(planet -> open.way(body.player(), planet.place()) == OpenBodies.Way.OPEN)
                        .toList()
                : before.solid();
        Set<String> closed = shut.getOrDefault(body.player(), Set.of());
        solid = solid.stream()
                .filter(planet -> !closed.contains(planet.place()))
                .toList();
        flights.put(body.player(), new Flight(now, feet, solid, ask ? 0 : before.age() + seconds));
        if (before == null) {
            events.announce(new Drifting(body.player()));
        }
        body.move(now.speed());
        speeds.put(body.player(), now.speed());
    }

    /** A player is in another area: their speed turns as the blocks there do. */
    private void arrived(FloatingBody body, SpaceAreas.Step step, Spot at) {
        PlayerId player = body.player();
        // Where they last stood is in the area they leave.
        footholds.remove(player);
        if (step.stand()) {
            flights.remove(player);
            speeds.put(player, Vec.ZERO);
            body.stop();
            return;
        }
        OpenSpace.Frame turned = new OpenSpace.Frame(Vec.ZERO, step.turn());
        speeds.put(player, turned.logical(speeds.get(player)));
        flights.computeIfPresent(
                player,
                (id, flight) -> new Flight(
                        flight.course().withSpeed(turned.logical(flight.course().speed()), vec(at)), at, List.of(), 1));
    }

    /** Whether they drifted over the line since the last tick; a teleport over it does not count. */
    private static boolean crossedOut(Vec foothold, Flight last, Vec position, double seconds) {
        return vec(last.at()).minus(foothold).length() <= RETURN_AT
                && position.minus(foothold).length() > RETURN_AT
                && position.minus(vec(last.at())).length()
                        <= last.course().speed().length() * seconds * 2 + 1;
    }

    /** The player keeps up with whoever pulls them, until the grip is lost. */
    private Course tow(PlayerId player, Spot at, Course now) {
        PlayerId by = towed.get(player);
        if (by == null) {
            return now;
        }
        Flight them = flights.get(by);
        Vec way = them == null || !them.at().world().equals(at.world())
                ? null
                : vec(them.at()).minus(vec(at));
        if (way == null || way.length() > TOW_LOST) {
            towed.remove(player, by);
            return now;
        }
        double behind = way.length() - TOW_GAP;
        Vec speed = them.course().speed();
        if (behind > 0) {
            speed = speed.plus(way.times(behind / way.length()));
        }
        return now.withSpeed(speed, vec(at));
    }

    enum Tow {
        STARTED,
        BY_ANOTHER,
        CIRCLE
    }

    /** One at a time, or two could take the same player, or each other, at once. */
    synchronized Tow tow(PlayerId player, PlayerId by) {
        PlayerId held = towed.get(player);
        if (held != null && !held.equals(by)) {
            return Tow.BY_ANOTHER;
        }
        // There is no circle yet, so this walk ends.
        for (PlayerId up = by; up != null; up = towed.get(up)) {
            if (up.equals(player)) {
                return Tow.CIRCLE;
            }
        }
        towed.put(player, by);
        return Tow.STARTED;
    }

    /** @return who was being pulled and is not any more, whether they or the one pulling asked */
    Set<PlayerId> stopTowing(PlayerId player) {
        Set<PlayerId> freed = new HashSet<>();
        towed.forEach((pulled, by) -> {
            if ((pulled.equals(player) || by.equals(player)) && towed.remove(pulled, by)) {
                freed.add(pulled);
            }
        });
        return freed;
    }

    /** Whether two floating players are in one world and this close. */
    boolean within(PlayerId one, PlayerId other, double reach) {
        Flight a = flights.get(one);
        Flight b = flights.get(other);
        return a != null
                && b != null
                && a.at().world().equals(b.at().world())
                && vec(a.at()).minus(vec(b.at())).length() <= reach;
    }

    private List<Body> sheetBodies(String world) {
        return places.in(world).map(PlaceSheet::bodies).orElse(List.of());
    }

    /** @param closest how near they were to its centre since the last tick */
    private void meet(PlayerId player, Body planet, double closest, double above, boolean stale) {
        String id = planet.place();
        double near = closest / planet.radius();
        if (near > BODY_REACH) {
            forget(shut, player, id);
            forget(told, player, id);
            return;
        }
        if (shut.getOrDefault(player, Set.of()).contains(id) || !stale && near > 2) {
            return;
        }
        OpenBodies.Way way = open.way(player, id);
        if (way != OpenBodies.Way.OPEN) {
            tell(player, id, way != OpenBodies.Way.NOT_ALLOWED);
            return;
        }
        if (near > 2) {
            return;
        }
        open.prepare(id);
        if (closest > planet.radius() + above) {
            return;
        }
        if (!open.ready(id)) {
            note(shut, player, id);
            tell(player, id, true);
        } else {
            arrive(player, id);
        }
    }

    private void arrive(PlayerId player, String id) {
        Arrival mine = new Arrival(id);
        if (arriving.putIfAbsent(player, mine) != null) {
            return;
        }
        CompletableFuture<Boolean> trip;
        try {
            trip = landing.land(player, id);
        } catch (RuntimeException e) {
            trip = CompletableFuture.failedFuture(e);
        }
        trip.whenComplete((arrived, error) -> {
            Log found = log;
            if (error != null && found != null) {
                found.error("Could not take a drifting player to " + id, error);
            }
            // Under the key's lock, so that leaving happens wholly before or after this.
            arriving.compute(player, (who, current) -> {
                boolean waiting = current == mine;
                if (Boolean.TRUE.equals(arrived)) {
                    speeds.put(player, Vec.ZERO);
                    if (!waiting) {
                        speeds.leave(player);
                    }
                } else if (waiting) {
                    note(shut, player, id);
                }
                return waiting ? null : current;
            });
        });
    }

    /** A landing that never ends must not keep them from ever landing again. */
    private void giveUpOnArrival(PlayerId player, double seconds) {
        Arrival arrival = arriving.get(player);
        if (arrival != null && (arrival.waited += seconds) > ARRIVAL_SECONDS && arriving.remove(player, arrival)) {
            note(shut, player, arrival.place);
        }
    }

    private void tell(PlayerId player, String placeId, boolean allowed) {
        if (note(told, player, placeId)) {
            landing.closed(player, placeId, allowed);
        }
    }

    private static boolean note(Map<PlayerId, Set<String>> bodies, PlayerId player, String id) {
        return bodies.computeIfAbsent(player, who -> ConcurrentHashMap.newKeySet())
                .add(id);
    }

    private static void forget(Map<PlayerId, Set<String>> bodies, PlayerId player, String id) {
        bodies.getOrDefault(player, new HashSet<>()).remove(id);
    }

    /** How close the straight way from one spot to the next came to a point. */
    private static double between(Vec from, Vec to, Vec point) {
        Vec way = to.minus(from);
        double length = way.dot(way);
        double along = length == 0 ? 0 : Math.clamp(point.minus(from).dot(way) / length, 0, 1);
        return point.minus(from.plus(way.times(along))).length();
    }

    /** Empty while the player is not floating. */
    Optional<Drift> drift(PlayerId player) {
        return Optional.ofNullable(flights.get(player))
                .map(flight -> new Drift(vec(flight.at()), flight.course().speed()));
    }

    /** Where a floating player last stood in this world. */
    Optional<Vec> home(PlayerId player) {
        Flight flight = flights.get(player);
        return Optional.ofNullable(footholds.get(player))
                .filter(foothold ->
                        flight != null && foothold.world().equals(flight.at().world()))
                .map(DriftModule::vec);
    }

    /** The planets and moons that take this floating player in. */
    List<Body> solid(PlayerId player) {
        Flight flight = flights.get(player);
        return flight == null ? List.of() : flight.solid();
    }

    /** The name of the planet or moon between a floating player and their way back. */
    Optional<String> inTheWay(PlayerId player) {
        Flight flight = flights.get(player);
        return flight == null
                ? Optional.empty()
                : home(player)
                        .flatMap(home -> WayBack.inTheWay(vec(flight.at()), home, flight.solid()))
                        .flatMap(body -> open.name(flight.solid(), body.position()));
    }

    /** Adds to the speed of a floating player on the next tick; nothing for anyone else. */
    void push(PlayerId player, Vec change) {
        if (Double.isFinite(change.length()) && flights.containsKey(player)) {
            pushes.merge(player, change, Vec::plus);
        }
    }

    /** Takes effect on the next tick. */
    void steer(PlayerId player, Vec speed) {
        flights.computeIfPresent(
                player,
                (id, flight) -> new Flight(
                        flight.course().withSpeed(speed, vec(flight.at())), flight.at(), flight.solid(), flight.age()));
    }

    private static Vec vec(Spot spot) {
        return new Vec(spot.x(), spot.y(), spot.z());
    }

    /** A landing under way. Told apart by identity, so that a late answer is not taken for a newer one. */
    private static final class Arrival {

        private final String place;
        private double waited;

        private Arrival(String place) {
            this.place = place;
        }
    }

    /** @param age seconds since the bodies were asked about */
    private record Flight(Course course, Spot at, List<Body> solid, double age) {}
}
