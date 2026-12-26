package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.ghost.GhostModule;
import net.ofatech.multiversaltale.domain.event.PlaceEntered;
import net.ofatech.multiversaltale.domain.event.PlaceEntering;
import net.ofatech.multiversaltale.domain.event.PlaceLeft;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Pull;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Takes players to places and back. Nobody is moved before the other side is ready. */
@AutoService(FeatureModule.class)
public final class Travel implements FeatureModule {

    static final String PERMISSION = "ofatech.multiversaltale.travel";

    private static final Duration LIMIT = Duration.ofSeconds(30);
    /** Shorter, because the player looks at a loading screen. */
    private static final Duration JOIN_LIMIT = Duration.ofSeconds(10);

    private static final Duration PAUSE = Duration.ofSeconds(5);
    private static final Duration NEXT_TRY = Duration.ofSeconds(10);

    private final Places places;
    private final GhostModule ghosts;
    private final PlaceWorlds worlds;
    private final ReturnPoints points;
    private final GiveUpModule givingUp;
    private final Movers movers;
    private final Permissions permissions;
    private final Bodies bodies;
    private final Messenger messenger;
    private final Translations translations;
    private final Clock clock;
    private final Scheduler scheduler;
    private final Log log;
    private final EventAsker entering;

    private final Map<PlayerId, Trip> trips = new ConcurrentHashMap<>();
    private final Map<PlayerId, String> refusals = new ConcurrentHashMap<>();
    private final Map<PlayerId, Instant> arrivals = new ConcurrentHashMap<>();

    /** The place each player is in. */
    private final Map<PlayerId, String> inPlace = new ConcurrentHashMap<>();

    private final EventPublisher events;

    private final SpaceAreas areas;

    /** How far out from a body players arrive in open space, in its radii; nothing pulls beyond 8. */
    private static final double ARRIVAL_RADII = 10;

    private static final List<Vec> ARRIVAL_SIDES =
            List.of(new Vec(1, 0, 0), new Vec(-1, 0, 0), new Vec(0, 0, 1), new Vec(0, 0, -1));

    /** When players in a closed place were last sent back. */
    private final Map<PlayerId, Instant> sentBack = new ConcurrentHashMap<>();
    /** Came back to life where there is no air. Saved, so it still holds after they rejoin or a restart. */
    private final Kept<Boolean> airless =
            new Kept<>("respawned", false, due -> due ? Map.of("due", 1.0) : Map.of(), found -> !found.isEmpty());

    private volatile Combat combat = player -> false;
    private volatile PlaceSettings settings;
    private Subscription goneOffline = () -> {};
    private Subscription teleports = () -> {};

    public Travel(
            Places places,
            SpaceAreas areas,
            PlaceWorlds worlds,
            ReturnPoints points,
            GiveUpModule givingUp,
            Movers movers,
            Permissions permissions,
            Bodies bodies,
            Messenger messenger,
            Translations translations,
            Clock clock,
            Scheduler scheduler,
            Log log,
            EventAsker entering,
            EventPublisher events,
            GhostModule ghosts) {
        this.ghosts = ghosts;
        this.events = events;
        this.places = places;
        this.areas = areas;
        this.worlds = worlds;
        this.points = points;
        this.givingUp = givingUp;
        this.movers = movers;
        this.permissions = permissions;
        this.bodies = bodies;
        this.messenger = messenger;
        this.translations = translations;
        this.clock = clock;
        this.scheduler = scheduler;
        this.log = log;
        this.entering = entering;
    }

    @Override
    public void setup(ModuleContext context) {
        movers.whenPlaced(this::instead);
        bodies.everySecond(this::turn);
        bodies.onRevived(this::revived);
        goneOffline = context.events().subscribe(PlayerLeft.class, event -> {
            PlayerId player = event.player().id();
            Trip trip = trips.get(player);
            if (trip != null) {
                finish(trip, TripEnd.LEFT);
            }
            arrivals.remove(player);
            refusals.remove(player);
            sentBack.remove(player);
            airless.leave(player);
            nowIn(player, null);
        });
    }

    /** Null for no place. */
    private void nowIn(PlayerId player, String place) {
        String before = place == null ? inPlace.remove(player) : inPlace.put(player, place);
        if (Objects.equals(before, place)) {
            return;
        }
        // Not on the player's turn: listeners are other mods' code.
        scheduler.runLater(Duration.ZERO, () -> {
            if (before != null) {
                events.publish(new PlaceLeft(player, before));
            }
            if (place != null) {
                events.publish(new PlaceEntered(player, place));
            }
        });
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(Combat.class).ifPresent(found -> combat = found);
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> settings = found);
        context.capabilities().find(PlayerKeep.class).ifPresent(airless::store);
        context.capabilities().find(TeleportRequests.class).ifPresent(found -> teleports = found.guard(teleportRule()));
    }

    @Override
    public void shutdown() {
        goneOffline.close();
        teleports.close();
        trips.values().forEach(trip -> finish(trip, TripEnd.FAILED));
    }

    /** Before Hytale puts a player in a world it picked: a turn there would erase the point of a place that went away. */
    private CompletableFuture<Optional<Spot>> instead(PlayerId player, String pickedWorld) {
        if (points.of(player).isEmpty() || places.in(pickedWorld).isPresent()) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        CompletableFuture<Optional<Spot>> found = new CompletableFuture<>();
        Scheduler.ScheduledTask limit = scheduler.runLater(JOIN_LIMIT, () -> found.complete(Optional.empty()));
        wayBack(player).exceptionally(this::nextWay).thenAccept(found::complete);
        return found.thenApply(spot -> {
            limit.cancel();
            if (spot.isEmpty()) {
                points.keep(player);
            }
            return spot;
        });
    }

    /** Hytale's respawn leaves a player in the world they died in, where they would only die again. */
    private void revived(PlayerId player) {
        if (movers.feet(player).filter(at -> withoutAir(at.world())).isPresent()) {
            respawnedWithoutAir(player, true);
        }
    }

    private void respawnedWithoutAir(PlayerId player, boolean due) {
        airless.put(player, due);
        airless.write(player);
    }

    void saveKept() {
        airless.save();
    }

    private boolean withoutAir(String world) {
        return places.in(world)
                .filter(place -> Air.of(place.pressure(), place.air()) == Air.NOT_BREATHABLE)
                .isPresent();
    }

    /**
     * Sends players out of worlds of ours that have no place any more, as after a reload, and out of places without air
     * after a respawn.
     */
    private void turn(LivingBody body) {
        PlayerId player = body.player();
        String world = body.head().world();
        nowIn(player, places.in(world).map(PlaceSheet::id).orElse(null));
        boolean respawned = airless.get(player) && withoutAir(world);
        if (!respawned) {
            respawnedWithoutAir(player, false);
        }
        boolean closed = places.in(world).isEmpty() && points.atPlace(world);
        if (body.dead() || !closed && !respawned) {
            sentBack.remove(player);
            return;
        }
        Instant last = sentBack.get(player);
        if (last != null && clock.now().isBefore(last.plus(NEXT_TRY))) {
            return;
        }
        sentBack.put(player, clock.now());
        begin(player, Why.CLOSED, from -> null, trip -> carry(trip, wayBack(player), false))
                .thenAccept(end -> {
                    if (end == TripEnd.ARRIVED) {
                        respawnedWithoutAir(player, false);
                        String why = closed ? "closed" : "respawned";
                        messenger.send(player, translations.text(player, "multiversaltale.travel." + why));
                    }
                });
    }

    /** Travel to every place, or only to this one. */
    boolean mayTravel(PlayerId player, String placeId) {
        return mayTravel(permissions, player, placeId);
    }

    static boolean mayTravel(Permissions permissions, PlayerId player, String placeId) {
        return permissions.has(player, PERMISSION) || permissions.has(player, permissionFor(placeId));
    }

    /** Another mod moves nobody between worlds; if it did, the answer is no, since only a trip saves the way back. */
    // ControlCore itself refuses a request between worlds, so a stranded player cannot leave by one, and it takes a
    // guard that throws as a no.
    private boolean mayTeleport(PlayerId player, PlayerId other, String from, String to) {
        if (ghosts.isGhost(player)) {
            return false;
        }
        if (!points.atPlace(to)) {
            return true;
        }
        Optional<PlaceSheet> place = places.in(to);
        return from.equals(to)
                && place.isPresent()
                && mayTravel(player, place.get().id())
                && !isTravelling(player)
                && !givingUp.stranded(player);
    }

    private TeleportRequests.Rule teleportRule() {
        return new TeleportRequests.Rule() {
            @Override
            public boolean mayTravel(PlayerId traveller, PlayerId other, String fromWorld, String toWorld) {
                return mayTeleport(traveller, other, fromWorld, toWorld);
            }

            @Override
            public Optional<String> reasonFor(PlayerId traveller, String fromWorld) {
                return teleportRefusal(traveller, fromWorld)
                        .map(why -> translations.text(traveller, "multiversaltale.travel." + why));
            }
        };
    }

    /** What about the traveller or where they stand refuses; empty when it is about where they would go. */
    private Optional<String> teleportRefusal(PlayerId player, String from) {
        if (ghosts.isGhost(player)) {
            return Optional.of("ghost");
        }
        Optional<PlaceSheet> place = places.in(from);
        if (!points.atPlace(from) || place.isEmpty()) {
            return Optional.empty();
        }
        if (givingUp.stranded(player)) {
            return Optional.of("stranded");
        }
        if (isTravelling(player)) {
            return Optional.of("already_travelling");
        }
        return mayTravel(player, place.get().id()) ? Optional.empty() : Optional.of("not_allowed");
    }

    static String permissionFor(String placeId) {
        return PERMISSION + "." + placeId.replace(':', '.');
    }

    /** Why the last trip that ended {@code REFUSED} was refused; blank if the other mod gave no words. */
    Optional<String> refusal(PlayerId player) {
        return Optional.ofNullable(refusals.get(player));
    }

    boolean isTravelling(PlayerId player) {
        return trips.containsKey(player);
    }

    CompletableFuture<TripEnd> go(PlayerId player, String placeId) {
        return go(player, placeId, Why.ASKED);
    }

    /** Reaching a planet or moon while adrift. It is not a choice, so being stranded does not stop it. */
    CompletableFuture<TripEnd> land(PlayerId player, String placeId) {
        // The main world is nobody's place: landing on it takes them back where they left it.
        if (places.main().filter(main -> main.id().equals(placeId)).isPresent()) {
            return begin(
                    player,
                    Why.LANDED,
                    from -> points.atPlace(from.world()) ? null : TripEnd.NOT_AWAY,
                    trip -> carry(trip, wayBack(player), false));
        }
        return go(player, placeId, Why.LANDED);
    }

    /** To a spot of its own inside a place, such as a station. The place's permission is asked. */
    CompletableFuture<TripEnd> goNear(PlayerId player, String placeId, Spot spot) {
        return go(player, placeId, Why.ASKED, spot);
    }

    private CompletableFuture<TripEnd> go(PlayerId player, String placeId, Why why) {
        return go(player, placeId, why, null);
    }

    private CompletableFuture<TripEnd> go(PlayerId player, String placeId, Why why, Spot near) {
        Optional<PlaceSheet> found = places.get(placeId);
        if (found.isEmpty()) {
            return CompletableFuture.completedFuture(TripEnd.UNKNOWN_PLACE);
        }
        if (!mayTravel(player, placeId)) {
            return CompletableFuture.completedFuture(TripEnd.NOT_ALLOWED);
        }
        PlaceSheet place = found.get();
        // A spot of its own is a station: the player is in its place already and can fly there.
        TripEnd here = near == null ? TripEnd.ALREADY_THERE : TripEnd.ALREADY_IN_SPACE;
        Refusal there = from -> from.world().equals(place.worldName()) ? here : null;
        return begin(player, why, there, trip -> {
            trip.to = placeId;
            trip.near = near;
            entering.ask(PlaceEntering.class, () -> new PlaceEntering(player, placeId), PlaceEntering::cancelled)
                    .thenAccept(refused -> answered(trip, refused))
                    .exceptionally(error -> {
                        log.error("A trip failed", error);
                        finish(trip, TripEnd.FAILED);
                        return null;
                    });
        });
    }

    /** What other mods said. The answer can take a second, so the place and the permission are looked up again. */
    private void answered(Trip trip, Optional<String> refused) {
        if (refused.isPresent()) {
            // Under the same lock as finish, so a player who left meanwhile gets no reason kept.
            synchronized (trip) {
                if (!trip.over) {
                    refusals.put(trip.player, refused.get());
                }
            }
            finish(trip, TripEnd.REFUSED);
            return;
        }
        TripEnd no = noMore(trip);
        if (no != null) {
            finish(trip, no);
        } else if (!trip.isOver()) {
            enter(trip, places.get(trip.to).orElseThrow());
        }
    }

    /** Null while the place of this trip is still there and the player may still go to it. */
    private TripEnd noMore(Trip trip) {
        if (places.get(trip.to).isEmpty()) {
            return TripEnd.UNKNOWN_PLACE;
        }
        return mayTravel(trip.player, trip.to) ? null : TripEnd.NOT_ALLOWED;
    }

    private void enter(Trip trip, PlaceSheet place) {
        if (worlds.hadNoSafeSpot(place)) {
            finish(trip, TripEnd.NO_SAFE_SPOT);
            return;
        }
        CompletableFuture<Optional<Spot>> entrance = worlds.open(place).thenCompose(ready -> {
            if (!ready) {
                finish(trip, TripEnd.UNAVAILABLE);
                return CompletableFuture.completedFuture(Optional.empty());
            }
            if (trip.near != null) {
                return movers.near(trip.near);
            }
            if (place.floating() && !place.bodies().isEmpty()) {
                Optional<Spot> clear = Optional.of(place)
                        .filter(ours -> ours.id().equals(Stations.OPEN_SPACE))
                        .flatMap(ours -> areas.arrival(trip.from))
                        .or(() -> arrival(place));
                if (clear.isEmpty()) {
                    finish(trip, TripEnd.UNAVAILABLE);
                }
                return CompletableFuture.completedFuture(clear);
            }
            return movers.entrance(place.worldName(), !place.floating()).thenApply(spot -> {
                if (spot.isEmpty()) {
                    worlds.foundNoSafeSpot(place);
                }
                return spot;
            });
        });
        carry(trip, entrance, true);
    }

    /** 10 radii from the first body, on the first side that no body's pull reaches; empty when there is none. */
    private static Optional<Spot> arrival(PlaceSheet place) {
        Body first = place.bodies().getFirst();
        return ARRIVAL_SIDES.stream()
                .map(side -> first.position().plus(side.times(ARRIVAL_RADII * first.radius())))
                .filter(spot -> Pull.clearOfAll(spot, place.bodies()))
                .findFirst()
                .map(spot -> new Spot(place.worldName(), spot.x(), spot.y(), spot.z()));
    }

    /** Free, without a permission, and also from a place that is broken or gone. */
    CompletableFuture<TripEnd> back(PlayerId player) {
        return begin(
                player,
                Why.ASKED,
                from -> points.atPlace(from.world()) ? null : TripEnd.NOT_AWAY,
                trip -> carry(trip, wayBack(player), false));
    }

    /** For players who survived long enough in space, which {@link Survivors} decides. */
    CompletableFuture<TripEnd> backAsSurvivor(PlayerId player) {
        return begin(player, Why.SURVIVED, from -> null, trip -> carry(trip, wayBack(player), false));
    }

    private CompletableFuture<Optional<Spot>> wayBack(PlayerId player) {
        CompletableFuture<Optional<Spot>> nothing = CompletableFuture.completedFuture(Optional.empty());
        Optional<Spot> point = points.of(player);
        return nothing.thenCompose(none -> point.map(movers::near).orElse(nothing))
                .exceptionally(this::nextWay)
                .thenCompose(spot -> spot.isPresent() || point.isEmpty()
                        ? CompletableFuture.completedFuture(spot)
                        : movers.entrance(point.get().world(), true))
                .exceptionally(this::nextWay)
                .thenCompose(
                        spot -> spot.isPresent() ? CompletableFuture.completedFuture(spot) : movers.mainEntrance());
    }

    private Optional<Spot> nextWay(Throwable error) {
        log.error("One way back failed, trying the next", error);
        return Optional.empty();
    }

    private CompletableFuture<TripEnd> begin(PlayerId player, Why why, Refusal refusal, Consumer<Trip> work) {
        Optional<Spot> from = movers.feet(player);
        TripEnd no = from.isEmpty() ? TripEnd.LEFT : refusal.of(from.get());
        if (no == null) {
            no = refused(player, why);
        }
        if (no == null && why != Why.CLOSED && tooSoon(player)) {
            no = TripEnd.TOO_SOON;
        }
        if (no != null) {
            return CompletableFuture.completedFuture(no);
        }
        Trip trip = new Trip(player, why);
        // Read here: what follows may run away from the thread of the player's world.
        trip.from = from.orElseThrow().world();
        if (trips.putIfAbsent(player, trip) != null) {
            return CompletableFuture.completedFuture(TripEnd.ALREADY_TRAVELLING);
        }
        synchronized (trip) {
            trip.limit = scheduler.runLater(LIMIT, () -> stopWaiting(trip));
        }
        try {
            work.accept(trip);
        } catch (RuntimeException e) {
            log.error("A trip failed", e);
            finish(trip, TripEnd.FAILED);
        }
        return trip.end;
    }

    private void carry(Trip trip, CompletableFuture<Optional<Spot>> destination, boolean outward) {
        destination
                .thenCompose(spot -> spot.map(to -> move(trip, to, outward))
                        .orElseGet(() -> CompletableFuture.completedFuture(TripEnd.NO_SAFE_SPOT)))
                .whenComplete((end, error) -> {
                    if (error != null) {
                        log.error("A trip failed", error);
                    }
                    finish(trip, error == null ? end : TripEnd.FAILED);
                });
    }

    private CompletableFuture<TripEnd> move(Trip trip, Spot to, boolean outward) {
        PlayerId player = trip.player;
        Optional<Spot> from = movers.feet(player);
        TripEnd no = from.isEmpty() ? TripEnd.LEFT : refused(player, trip.why);
        if (no == null && outward) {
            // Opening the world can take half a minute.
            no = noMore(trip);
        }
        if (no != null) {
            return CompletableFuture.completedFuture(no);
        }
        // Under the same lock as finish, so a trip that just ended cannot leave a point behind.
        synchronized (trip) {
            if (trip.over) {
                return CompletableFuture.completedFuture(TripEnd.LEFT);
            }
            if (outward && !points.leave(player, from.get())) {
                return CompletableFuture.completedFuture(TripEnd.NOT_SAVED);
            }
            trip.limit.cancel();
            trip.moving = true;
            trip.limit = scheduler.runLater(LIMIT, () -> stopWaiting(trip));
        }
        return movers.move(player, to).thenApply(done -> {
            if (outward && trip.isOver()) {
                // Moved after we gave up on it: the point was let go, and the player needs it after all.
                points.leave(player, from.get());
            }
            return TripEnd.ARRIVED;
        });
    }

    private void stopWaiting(Trip trip) {
        finish(trip, trip.isMoving() ? TripEnd.FAILED : TripEnd.STILL_OPENING);
    }

    /** The only way a trip ends. The first reason counts. */
    private void finish(Trip trip, TripEnd end) {
        synchronized (trip) {
            if (trip.over) {
                return;
            }
            trip.over = true;
            trip.limit.cancel();
        }
        if (end == TripEnd.ARRIVED) {
            arrivals.put(trip.player, clock.now());
        } else {
            points.stayed(trip.player);
        }
        trips.remove(trip.player, trip);
        trip.end.complete(end);
    }

    private volatile Predicate<PlayerId> watching = player -> false;

    /** Who only watches a realm, and so goes nowhere at their own wish. */
    void onlyWatching(Predicate<PlayerId> who) {
        watching = who;
    }

    private TripEnd refused(PlayerId player, Why why) {
        if (why == Why.CLOSED) {
            return null;
        }
        if (ghosts.isGhost(player)) {
            return TripEnd.GHOST;
        }
        if (why == Why.ASKED && watching.test(player)) {
            return TripEnd.WATCHING;
        }
        PlaceSettings now = settings;
        if (combat.fighting(player) && (now == null || !now.travelInFights())) {
            return TripEnd.IN_FIGHT;
        }
        return why == Why.ASKED && givingUp.stranded(player) ? TripEnd.STRANDED : null;
    }

    private boolean tooSoon(PlayerId player) {
        Instant arrival = arrivals.get(player);
        return arrival != null && clock.now().isBefore(arrival.plus(PAUSE));
    }

    private enum Why {
        ASKED,
        LANDED,
        /** Being stranded does not stop this one. */
        SURVIVED,
        /** The place went away or has no air, so nothing may keep the player there. */
        CLOSED
    }

    /** Null if the trip may start from here. */
    private interface Refusal {
        TripEnd of(Spot from);
    }

    private static final class Trip {

        private final PlayerId player;
        private final Why why;
        private final CompletableFuture<TripEnd> end = new CompletableFuture<>();
        private Scheduler.ScheduledTask limit = () -> {};
        private boolean moving;
        private boolean over;
        /** The place an outward trip goes to. */
        private String to;

        private Spot near;

        /** The world the player was in when the trip began. */
        private String from;

        private Trip(PlayerId player, Why why) {
            this.player = player;
            this.why = why;
        }

        private synchronized boolean isMoving() {
            return moving;
        }

        private synchronized boolean isOver() {
            return over;
        }
    }
}
