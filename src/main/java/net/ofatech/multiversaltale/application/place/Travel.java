package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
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

    private final Places places;
    private final PlaceWorlds worlds;
    private final ReturnPoints points;
    private final GiveUpModule givingUp;
    private final Movers movers;
    private final Permissions permissions;
    private final Clock clock;
    private final Scheduler scheduler;
    private final Log log;

    private final Map<PlayerId, Trip> trips = new ConcurrentHashMap<>();
    private final Map<PlayerId, Instant> arrivals = new ConcurrentHashMap<>();

    private volatile Combat combat = player -> false;
    private volatile PlaceSettings settings;
    private Subscription goneOffline = () -> {};

    public Travel(
            Places places,
            PlaceWorlds worlds,
            ReturnPoints points,
            GiveUpModule givingUp,
            Movers movers,
            Permissions permissions,
            Clock clock,
            Scheduler scheduler,
            Log log) {
        this.places = places;
        this.worlds = worlds;
        this.points = points;
        this.givingUp = givingUp;
        this.movers = movers;
        this.permissions = permissions;
        this.clock = clock;
        this.scheduler = scheduler;
        this.log = log;
    }

    /** How a trip ended. Only {@link #ARRIVED} moved the player. */
    enum End {
        ARRIVED,
        UNKNOWN_PLACE,
        NOT_ALLOWED,
        ALREADY_THERE,
        NOT_AWAY,
        IN_FIGHT,
        STRANDED,
        ALREADY_TRAVELLING,
        TOO_SOON,
        UNAVAILABLE,
        STILL_OPENING,
        NO_SAFE_SPOT,
        NOT_SAVED,
        FAILED,
        LEFT
    }

    @Override
    public void setup(ModuleContext context) {
        movers.whenPlaced(this::instead);
        goneOffline = context.events().subscribe(PlayerLeft.class, event -> {
            PlayerId player = event.player().id();
            Trip trip = trips.get(player);
            if (trip != null) {
                finish(trip, End.LEFT);
            }
            arrivals.remove(player);
        });
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(Combat.class).ifPresent(found -> combat = found);
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> settings = found);
    }

    @Override
    public void shutdown() {
        goneOffline.close();
        trips.values().forEach(trip -> finish(trip, End.FAILED));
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

    CompletableFuture<End> go(PlayerId player, String placeId) {
        Optional<PlaceSheet> found = places.get(placeId);
        if (found.isEmpty()) {
            return CompletableFuture.completedFuture(End.UNKNOWN_PLACE);
        }
        if (!permissions.has(player, PERMISSION)) {
            return CompletableFuture.completedFuture(End.NOT_ALLOWED);
        }
        PlaceSheet place = found.get();
        return begin(player, from -> from.world().equals(place.worldName()) ? End.ALREADY_THERE : null, trip -> {
            CompletableFuture<Optional<Spot>> entrance = worlds.open(place).thenCompose(ready -> {
                if (!ready) {
                    finish(trip, End.UNAVAILABLE);
                    return CompletableFuture.completedFuture(Optional.empty());
                }
                return movers.entrance(place.worldName(), !place.floating());
            });
            carry(trip, entrance, true);
        });
    }

    /** Free, without a permission, and also from a place that is broken or gone. */
    CompletableFuture<End> back(PlayerId player) {
        return begin(
                player,
                from -> points.atPlace(from.world()) ? null : End.NOT_AWAY,
                trip -> carry(trip, wayBack(player), false));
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

    private CompletableFuture<End> begin(PlayerId player, Refusal refusal, Consumer<Trip> work) {
        Optional<Spot> from = movers.feet(player);
        End no = from.isEmpty() ? End.LEFT : refusal.of(from.get());
        if (no == null) {
            no = refused(player);
        }
        if (no == null && tooSoon(player)) {
            no = End.TOO_SOON;
        }
        if (no != null) {
            return CompletableFuture.completedFuture(no);
        }
        Trip trip = new Trip(player);
        if (trips.putIfAbsent(player, trip) != null) {
            return CompletableFuture.completedFuture(End.ALREADY_TRAVELLING);
        }
        synchronized (trip) {
            trip.limit = scheduler.runLater(LIMIT, () -> stopWaiting(trip));
        }
        try {
            work.accept(trip);
        } catch (RuntimeException e) {
            log.error("A trip failed", e);
            finish(trip, End.FAILED);
        }
        return trip.end;
    }

    private void carry(Trip trip, CompletableFuture<Optional<Spot>> destination, boolean outward) {
        destination
                .thenCompose(spot -> spot.map(to -> move(trip, to, outward))
                        .orElseGet(() -> CompletableFuture.completedFuture(End.NO_SAFE_SPOT)))
                .whenComplete((end, error) -> {
                    if (error != null) {
                        log.error("A trip failed", error);
                    }
                    finish(trip, error == null ? end : End.FAILED);
                });
    }

    private CompletableFuture<End> move(Trip trip, Spot to, boolean outward) {
        PlayerId player = trip.player;
        Optional<Spot> from = movers.feet(player);
        End no = from.isEmpty() ? End.LEFT : refused(player);
        if (no != null) {
            return CompletableFuture.completedFuture(no);
        }
        // Under the same lock as finish, so a trip that just ended cannot leave a point behind.
        synchronized (trip) {
            if (trip.over) {
                return CompletableFuture.completedFuture(End.LEFT);
            }
            if (outward && !points.leave(player, from.get())) {
                return CompletableFuture.completedFuture(End.NOT_SAVED);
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
            return End.ARRIVED;
        });
    }

    private void stopWaiting(Trip trip) {
        finish(trip, trip.isMoving() ? End.FAILED : End.STILL_OPENING);
    }

    /** The only way a trip ends. The first reason counts. */
    private void finish(Trip trip, End end) {
        synchronized (trip) {
            if (trip.over) {
                return;
            }
            trip.over = true;
            trip.limit.cancel();
        }
        if (end == End.ARRIVED) {
            arrivals.put(trip.player, clock.now());
        } else {
            points.stayed(trip.player);
        }
        trips.remove(trip.player, trip);
        trip.end.complete(end);
    }

    private End refused(PlayerId player) {
        PlaceSettings now = settings;
        if (combat.fighting(player) && (now == null || !now.travelInFights())) {
            return End.IN_FIGHT;
        }
        return givingUp.stranded(player) ? End.STRANDED : null;
    }

    private boolean tooSoon(PlayerId player) {
        Instant arrival = arrivals.get(player);
        return arrival != null && clock.now().isBefore(arrival.plus(PAUSE));
    }

    /** Null if the trip may start from here. */
    private interface Refusal {
        End of(Spot from);
    }

    private static final class Trip {

        private final PlayerId player;
        private final CompletableFuture<End> end = new CompletableFuture<>();
        private Scheduler.ScheduledTask limit = () -> {};
        private boolean moving;
        private boolean over;

        private Trip(PlayerId player) {
            this.player = player;
        }

        private synchronized boolean isMoving() {
            return moving;
        }

        private synchronized boolean isOver() {
            return over;
        }
    }
}
