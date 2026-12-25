package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.place.PlaceExposure;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler.ScheduledTask;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

/** Lightning and meteors: a marked spot near a player, then the hit, with roofs, full rooms and time to get away. */
@AutoService(FeatureModule.class)
public final class StormModule implements FeatureModule {

    /** How long a player is warned before anything can hit them, also after arriving or a death. */
    private static final Duration WARNED = Duration.ofSeconds(60);

    private static final Duration BETWEEN_HITS = Duration.ofSeconds(5);
    /** A player not seen for this long was away. */
    private static final Duration AWAY = Duration.ofMillis(2500);

    /** A mark not looked at this soon after its time is over; the turn comes once a second. */
    private static final Duration LATE = Duration.ofMillis(1500);

    private static final Duration SECOND = Duration.ofSeconds(1);

    /** The chance of a new spot per second and player, at a sheet's strength 1. */
    private static final double CHANCE = 1.0 / 20;

    private static final double HARM = 0.25;

    private static final Map<String, Hazard> HAZARDS = Map.of(
            PlanetWeather.STORM,
            new Hazard(
                    "multiversaltale.sky.storm.danger",
                    "multiversaltale.death.lightning",
                    LivingBody.Sign.MARK,
                    LivingBody.Sign.STRIKE,
                    Duration.ofSeconds(3),
                    0,
                    8,
                    3,
                    false),
            PlanetWeather.METEORS,
            new Hazard(
                    "multiversaltale.sky.meteors.danger",
                    "multiversaltale.death.meteor",
                    LivingBody.Sign.METEOR,
                    LivingBody.Sign.CRASH,
                    Duration.ofSeconds(5),
                    24,
                    64,
                    4,
                    true));

    private final Function<String, Optional<String>> shown;
    private final Places places;
    private final BiPredicate<PlayerId, Spot> keptOut;
    private final Messenger messenger;
    private final Translations translations;
    private final Clock clock;
    private final Bodies bodies;
    private final Craters craters;
    private final DoubleSupplier random;

    private final Map<PlayerId, Stay> stays = new ConcurrentHashMap<>();
    /** By world name. */
    private final Map<String, Queue<Strike>> strikes = new ConcurrentHashMap<>();

    private PlaceSettings settings;
    private Subscription left = () -> {};
    private Subscription joined = () -> {};
    private ScheduledTask sweeping = () -> {};
    /** A turn stays registered with the game, so it has to know whether it is still ours. */
    private volatile int run;

    public StormModule(
            SkyRunner sky,
            Places places,
            PlaceExposure exposure,
            Messenger messenger,
            Translations translations,
            Clock clock,
            Bodies bodies,
            Craters craters) {
        this(
                sky::shownKind,
                places,
                exposure::keptOut,
                messenger,
                translations,
                clock,
                bodies,
                craters,
                () -> ThreadLocalRandom.current().nextDouble());
    }

    StormModule(
            Function<String, Optional<String>> shown,
            Places places,
            BiPredicate<PlayerId, Spot> keptOut,
            Messenger messenger,
            Translations translations,
            Clock clock,
            Bodies bodies,
            Craters craters,
            DoubleSupplier random) {
        this.bodies = bodies;
        this.craters = craters;
        this.shown = shown;
        this.places = places;
        this.keptOut = keptOut;
        this.messenger = messenger;
        this.translations = translations;
        this.clock = clock;
        this.random = random;
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            settings = found;
            craters.start(context);
            stopListening();
            int ours = ++run;
            bodies.everySecond(body -> {
                if (ours == run) {
                    turn(body);
                }
            });
            // The game may look at a player once more after they left, so this does not count on that event.
            sweeping = context.scheduler().schedule(SECOND, SECOND, this::sweep);
            left = context.events()
                    .subscribe(
                            PlayerLeft.class,
                            event -> stays.remove(event.player().id()));
            // A last turn after leaving may have warned the old connection: the new one has to be told itself.
            joined = context.events()
                    .subscribe(
                            PlayerJoined.class,
                            event -> stays.remove(event.player().id()));
        });
    }

    int kept() {
        return stays.size();
    }

    @Override
    public void shutdown() {
        run++;
        stopListening();
        craters.stop();
        stays.clear();
        strikes.clear();
    }

    private void stopListening() {
        sweeping.cancel();
        left.close();
        joined.close();
    }

    private void sweep() {
        Instant now = clock.now();
        stays.values().removeIf(stay -> now.isAfter(stay.seen.plus(AWAY)));
    }

    private void turn(LivingBody body) {
        Spot head = body.head();
        String world = head.world();
        PlayerId player = body.player();
        String kind = shown.apply(world).orElse("");
        Hazard hazard = HAZARDS.get(kind);
        if (hazard == null) {
            stays.remove(player);
            return;
        }
        // The dead and the protected are left alone, and get their warning again afterwards.
        boolean harm = settings.weatherHurts() && !body.dead() && body.canBeHurt();
        if (!harm && !hazard.shownWithoutHarm) {
            stays.remove(player);
            return;
        }
        Instant now = clock.now();
        OptionalLong teleported = body.lastTeleport();
        Stay stay = stays.get(player);
        if (stay == null
                || !stay.world.equals(world)
                || stay.hazard != hazard
                || now.isAfter(stay.seen.plus(AWAY))
                || teleported.isPresent() && !teleported.equals(stay.teleported)) {
            stay = new Stay(world, hazard);
            stays.put(player, stay);
        }
        stay.seen = now;
        stay.teleported = teleported;
        if (!harm) {
            stay.warned = null;
        } else if (stay.warned == null) {
            // Sent first: nobody is hit who was not told.
            messenger.send(player, translations.text(player, hazard.warning));
            stay.warned = now;
        }
        // Asked every second, so that the rooms here are already searched when it counts.
        boolean inRoom = harm && keptOut.test(player, head);
        if (harm && now.isBefore(stay.warned.plus(WARNED))) {
            return;
        }
        Queue<Strike> here = strikes.computeIfAbsent(world, name -> new ConcurrentLinkedQueue<>());
        // First: a mark nobody was there for is over, not waiting.
        here.removeIf(strike -> now.isAfter(strike.due.plus(LATE)));
        for (Strike strike : here) {
            if (strike.hazard != hazard || now.isBefore(strike.due) || !strike.judged.add(player)) {
                continue;
            }
            if (strike.judged.size() == 1) {
                body.show(hazard.struck, strike.at);
                if (hazard.struck == LivingBody.Sign.CRASH) {
                    craters.hit(strike.at);
                }
            }
            boolean near = Math.hypot(head.x() - strike.at.x(), head.z() - strike.at.z()) <= hazard.reach
                    && Math.abs(head.y() - strike.at.y()) <= hazard.reach + 1;
            // Looked at now, not when the spot was marked.
            if (harm && near && !inRoom && body.openSky() && !now.isBefore(stay.hit.plus(BETWEEN_HITS))) {
                stay.hit = now;
                body.strike(hazard.death, HARM);
            }
        }
        if (!now.isBefore(stay.next) && random.getAsDouble() < CHANCE * strength(world, kind)) {
            double first = random.getAsDouble();
            double second = random.getAsDouble();
            double x;
            double z;
            if (hazard.nearest == 0) {
                x = head.x() + (first * 2 - 1) * hazard.farthest;
                z = head.z() + (second * 2 - 1) * hazard.farthest;
            } else {
                double far = hazard.nearest + first * (hazard.farthest - hazard.nearest);
                x = head.x() + Math.cos(second * 2 * Math.PI) * far;
                z = head.z() + Math.sin(second * 2 * Math.PI) * far;
            }
            OptionalDouble ground = body.ground(x, z);
            if (ground.isPresent()) {
                Spot at = new Spot(world, x, ground.getAsDouble() + 1, z);
                stay.next = now.plus(hazard.ahead);
                // Shown first: nothing hits without its mark.
                if (body.show(hazard.coming, at)) {
                    here.add(new Strike(hazard, at, stay.next));
                }
            }
        }
    }

    private double strength(String world, String kind) {
        return places.in(world).stream()
                .flatMap(place -> place.planetWeather().stream())
                .filter(weather -> weather.kind().equals(kind))
                .mapToDouble(PlanetWeather::strength)
                .findFirst()
                .orElse(1);
    }

    /** One kind of thing that falls; {@code nearest} 0 spreads the spots around the player. */
    private record Hazard(
            String warning,
            String death,
            LivingBody.Sign coming,
            LivingBody.Sign struck,
            Duration ahead,
            double nearest,
            double farthest,
            double reach,
            boolean shownWithoutHarm) {}

    /** One player's time under such a weather without a break. */
    private static final class Stay {

        private final String world;
        private final Hazard hazard;
        private volatile Instant seen;
        private OptionalLong teleported = OptionalLong.empty();
        /** Since when this player can be hurt, and so knows of the danger; null while they cannot. */
        private Instant warned;

        private Instant hit = Instant.EPOCH;
        private Instant next = Instant.EPOCH;

        private Stay(String world, Hazard hazard) {
            this.world = world;
            this.hazard = hazard;
        }
    }

    private record Strike(Hazard hazard, Spot at, Instant due, Set<PlayerId> judged) {

        private Strike(Hazard hazard, Spot at, Instant due) {
            this(hazard, at, due, ConcurrentHashMap.newKeySet());
        }
    }
}
