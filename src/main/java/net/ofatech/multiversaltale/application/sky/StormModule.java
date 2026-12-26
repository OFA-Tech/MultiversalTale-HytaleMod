package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.place.PlaceExposure;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.event.WeatherStruck;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.WeatherKind;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler.ScheduledTask;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Lightning, meteors and tornados: seen before they hit, with roofs, full rooms and time to get away. */
@AutoService(FeatureModule.class)
public final class StormModule implements FeatureModule {

    /** How long a player is warned before anything can hit them, also after arriving or a death. */
    private static final Duration WARNED = Duration.ofSeconds(60);

    /** How far from a player another mod's kind is aimed, and how near to one who waits it never is. */
    private static final double AIMED_WITHIN = 8;

    private static final Duration BETWEEN_HITS = Duration.ofSeconds(5);
    /** A player not seen for this long was away. */
    private static final Duration AWAY = Duration.ofMillis(2500);
    /** From the mark to the strike of another mod's kind that hurts. */
    private static final Duration MARKED = Duration.ofSeconds(3);
    /** How long somebody listed in a world but without a turn holds strikes back: dead or loading may get none. */
    private static final Duration UNSEEN = Duration.ofSeconds(10);
    /** Strikes not yet told of; more are not kept. */
    private static final int UNTOLD = 1000;

    /** A mark not looked at this soon after its time is over; the turn comes once a second. */
    private static final Duration LATE = Duration.ofMillis(1500);

    private static final Duration SECOND = Duration.ofSeconds(1);

    /** With no player this close, no block changes. */
    private static final double AROUND = 96;

    /** The chance of a new spot per second and player, at a sheet's strength 1. */
    private static final double CHANCE = 1.0 / 20;

    private static final double HARM = 0.25;

    /** While they can hurt, this share of meteors lands close, at most this far. */
    private static final double CLOSE_SHARE = 0.25;

    private static final double CLOSE = 8;

    /** A tornado's column, in blocks and blocks a second; players walk at 1.65 and run at 5.5. */
    private static final double FROM = 40;

    private static final double PASSES_WITHIN = 8;
    private static final double PATH = 96;
    private static final double SPEED = 0.8;
    private static final double[] MARKED_AHEAD = {6, 12};
    private static final Duration NEXT_COLUMN = Duration.ofSeconds(30);
    /** A column this young harms nobody: it may have started on top of somebody else than who it was made for. */
    private static final Duration YOUNG = Duration.ofSeconds(10);
    /** Leaves and plants a column takes in one step, and in all its life. */
    private static final int LEAVES_A_STEP = 4;

    private static final int LEAVES = 200;
    /** Turns come once a second, give or take. */
    private static final Duration STEP = Duration.ofMillis(900);

    private static final Duration BETWEEN_STRIPS = Duration.ofSeconds(1);
    private static final long NOT_HANDED = Long.MIN_VALUE;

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
                    true),
            PlanetWeather.TORNADO,
            new Hazard(
                    "multiversaltale.sky.tornado.danger",
                    "multiversaltale.death.tornado",
                    LivingBody.Sign.WHIRL,
                    LivingBody.Sign.WHIRL,
                    Duration.ZERO,
                    0,
                    0,
                    6,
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
    private final WeatherKinds kinds;
    private final SkyWorlds worlds;
    private final EventPublisher events;
    private final ModLookup mods;

    /** Told by the sweep: listeners are other mods' code. */
    private final Queue<WeatherStruck> struck = new LinkedBlockingQueue<>(UNTOLD);
    /** Where each player's last turn was, whether or not anything can happen to them. */
    private final Map<PlayerId, Looked> looked = new ConcurrentHashMap<>();

    /** Players without a turn, since when a strike first found them listed in that world. */
    private final Map<PlayerId, Looked> listed = new ConcurrentHashMap<>();

    private final Failures failures = new Failures();
    private Scheduler scheduler;

    private final Map<PlayerId, Stay> stays = new ConcurrentHashMap<>();
    /** By world name. */
    private final Map<String, Queue<Strike>> strikes = new ConcurrentHashMap<>();

    /** By world name. */
    private final Map<String, Column> columns = new ConcurrentHashMap<>();

    private PlaceSettings settings;
    private Log log;
    private Subscription left = () -> {};
    private Subscription joined = () -> {};
    private ScheduledTask sweeping = () -> {};
    /** A turn stays registered with the game, so it has to know whether it is still ours. */
    private volatile int run;

    /** Tells one showing of a weather from the next one of the same kind. */
    private final ToLongFunction<String> since;

    public StormModule(
            SkyRunner sky,
            Places places,
            PlaceExposure exposure,
            Messenger messenger,
            Translations translations,
            Clock clock,
            Bodies bodies,
            Craters craters,
            SkyEntries entries,
            SkyWorlds worlds,
            EventPublisher events,
            ModLookup mods) {
        this(
                sky::shownKind,
                places,
                exposure::keptOut,
                messenger,
                translations,
                clock,
                bodies,
                craters,
                () -> ThreadLocalRandom.current().nextDouble(),
                entries.kinds(),
                worlds,
                events,
                sky::shownSince,
                mods);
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
            DoubleSupplier random,
            WeatherKinds kinds,
            SkyWorlds worlds,
            EventPublisher events,
            ToLongFunction<String> since,
            ModLookup mods) {
        this.since = since;
        this.kinds = kinds;
        this.worlds = worlds;
        this.events = events;
        this.mods = mods;
        this.bodies = bodies;
        this.craters = craters;
        craters.watchedBy(this::anyoneNear);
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
        // Dead and risen between two turns: nothing kept about them is true where they are now.
        bodies.onRevived(player -> {
            stays.remove(player);
            looked.remove(player);
        });
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            settings = found;
            log = context.log();
            craters.start(context);
            stopListening();
            int ours = ++run;
            // Before the turns, which may need it at once.
            scheduler = context.scheduler();
            bodies.everySecond(body -> {
                if (ours == run) {
                    turn(body);
                }
            });
            // The game may look at a player once more after they left, so this does not count on that event.
            sweeping = scheduler.schedule(SECOND, SECOND, this::sweep);
            left = context.events()
                    .subscribe(PlayerLeft.class, event -> forget(event.player().id()));
            // A last turn after leaving may have warned the old connection: the new one has to be told itself.
            joined = context.events()
                    .subscribe(
                            PlayerJoined.class, event -> forget(event.player().id()));
        });
    }

    private boolean anyoneNear(Spot at) {
        return looked.values().stream()
                .map(one -> one.head)
                .filter(Objects::nonNull)
                .anyMatch(head -> head.world().equals(at.world())
                        && Math.hypot(Math.hypot(head.x() - at.x(), head.z() - at.z()), head.y() - at.y()) <= AROUND);
    }

    private void forget(PlayerId player) {
        stays.remove(player);
        looked.remove(player);
        listed.remove(player);
    }

    int kept() {
        return stays.size();
    }

    @Override
    public void shutdown() {
        run++;
        stopListening();
        craters.stop();
        struck.clear();
        stays.clear();
        looked.clear();
        listed.clear();
        strikes.clear();
        columns.clear();
    }

    private void stopListening() {
        sweeping.cancel();
        left.close();
        joined.close();
    }

    private void sweep() {
        try {
            Instant now = clock.now();
            stays.values().removeIf(stay -> now.isAfter(stay.seen.plus(AWAY)));
        } catch (Throwable e) {
            failures.report(log, "forget", "The players who are away could not be forgotten", e);
        }
        try {
            Instant now = clock.now();
            looked.values().removeIf(one -> now.isAfter(one.at.plus(AWAY)));
        } catch (Throwable e) {
            failures.report(log, "forget looked", "The players last looked at could not be forgotten", e);
        }
        try {
            // Gone from that world: back in it they are new there.
            listed.entrySet()
                    .removeIf(one -> !worlds.players(one.getValue().world).contains(one.getKey()));
        } catch (Throwable e) {
            failures.report(log, "forget listed", "The players who left a world could not be forgotten", e);
        }
        // Here and not on a world's thread: asking Hytale for its plugins there can freeze with an unload.
        // Each on its own, and nothing gets out: a repeating task that throws does not run again.
        try {
            kinds.prune(mods::runs);
            failures.worked("prune");
        } catch (Throwable e) {
            failures.report(log, "prune", "The weather kinds of unloaded mods could not be taken out", e);
        }
        try {
            for (WeatherStruck one = struck.poll(); one != null; one = struck.poll()) {
                events.publish(one);
            }
        } catch (Throwable e) {
            failures.report(log, "weather struck", "A weather strike could not be told of", e);
        }
    }

    private void turn(LivingBody body) {
        Spot head = body.head();
        String world = head.world();
        PlayerId player = body.player();
        if (body.dead()) {
            // Not looked at: they rise somewhere else, where nothing has been told them yet.
            looked.remove(player);
        } else {
            looked.put(player, new Looked(world, head, clock.now()));
            listed.remove(player);
        }
        String kind = shown.apply(world).orElse("");
        Optional<WeatherKind> added = kinds.find(kind);
        if (added.isPresent()) {
            columns.remove(world);
            turn(body, head, added.get());
            return;
        }
        Hazard hazard = HAZARDS.get(kind);
        boolean tornado = kind.equals(PlanetWeather.TORNADO);
        if (!tornado) {
            columns.remove(world);
        }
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
        Stay stay = stay(body, world, kind, now);
        stay.waiting = null;
        if (!harm) {
            stay.warned = null;
        } else if (stay.warned == null) {
            // Sent first: nobody is hit who was not told.
            messenger.send(player, translations.text(player, hazard.warning));
            stay.warned = now;
        }
        // Asked every second, so that the rooms here are already searched when it counts.
        boolean inRoom = harm && keptOut.test(player, head);
        // It moves and is seen whether or not anybody can be hurt yet.
        Column column = tornado ? move(body, head, now) : null;
        if (column != null) {
            strip(column, body, now);
        }
        if (harm && now.isBefore(stay.warned.plus(WARNED))) {
            return;
        }
        if (tornado) {
            if (harm
                    && column != null
                    && !now.isBefore(column.born.plus(YOUNG))
                    && near(head, column.at, hazard)
                    && !inRoom
                    && body.openSky()) {
                // Two slowings would hold somebody in the column's way.
                if (!body.frozen()) {
                    body.slow();
                }
                if (strike(body, stay, hazard, now)) {
                    struck.offer(new WeatherStruck(world, kind, column.at));
                }
            }
            return;
        }
        Queue<Strike> here = strikes.computeIfAbsent(world, name -> new ConcurrentLinkedQueue<>());
        // First: a mark nobody was there for is over, not waiting.
        here.removeIf(strike -> now.isAfter(strike.due.plus(LATE)));
        for (Strike strike : here) {
            if (strike.hazard != hazard
                    || now.isBefore(strike.due)
                    || !anyoneNear(strike.at)
                    || !strike.judged.add(player)) {
                continue;
            }
            if (strike.judged.size() == 1) {
                body.show(hazard.struck, strike.at);
                struck.offer(new WeatherStruck(world, kind, strike.at));
                if (hazard.struck == LivingBody.Sign.CRASH) {
                    craters.hit(strike.at);
                }
            }
            // Looked at now, not when the spot was marked.
            if (harm && near(head, strike.at, hazard) && !inRoom && body.openSky()) {
                strike(body, stay, hazard, now);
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
                if (harm && hazard.coming == LivingBody.Sign.METEOR) {
                    // One draw for both, so that with harm off every meteor lands where it always did.
                    far = first < CLOSE_SHARE
                            ? first / CLOSE_SHARE * CLOSE
                            : hazard.nearest
                                    + (first - CLOSE_SHARE) / (1 - CLOSE_SHARE) * (hazard.farthest - hazard.nearest);
                }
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

    /** The player's time under this weather, begun anew after a break, another place or a teleport. */
    private Stay stay(LivingBody body, String world, String kind, Instant now) {
        PlayerId player = body.player();
        OptionalLong teleported = body.lastTeleport();
        Stay stay = stays.get(player);
        if (stay == null
                || !stay.world.equals(world)
                || !stay.kind.equals(kind)
                || now.isAfter(stay.seen.plus(AWAY))
                || teleported.isPresent() && !teleported.equals(stay.teleported)) {
            stay = new Stay(world, kind, now);
            stays.put(player, stay);
        }
        stay.seen = now;
        stay.teleported = teleported;
        return stay;
    }

    /** A kind of another mod: we decide when and where, its own code does the rest. */
    private void turn(LivingBody body, Spot head, WeatherKind kind) {
        PlayerId player = body.player();
        String world = head.world();
        boolean harm = kind.hurts() && !body.dead() && body.canBeHurt();
        if (!callable(kind, world) || kind.hurts() && !harm) {
            stays.remove(player);
            return;
        }
        Instant now = clock.now();
        Stay stay = stay(body, world, kind.id(), now);
        stay.waiting = null;
        if (harm) {
            if (stay.warned == null) {
                messenger.send(
                        player,
                        translations
                                .text(player, "multiversaltale.sky.added.danger")
                                .replace("{event}", translations.text(player, kind.title())));
                stay.warned = now;
            }
            boolean inRoom = keptOut.test(player, head);
            if (now.isBefore(stay.warned.plus(WARNED))) {
                stay.waiting = head;
                return;
            }
            if (inRoom) {
                return;
            }
        }
        if (random.getAsDouble() >= CHANCE * strength(world, kind.id())) {
            return;
        }
        double x = head.x() + (random.getAsDouble() * 2 - 1) * AIMED_WITHIN;
        double z = head.z() + (random.getAsDouble() * 2 - 1) * AIMED_WITHIN;
        OptionalDouble ground = body.ground(x, z);
        if (ground.isPresent()) {
            Spot at = new Spot(world, x, ground.getAsDouble() + 1, z);
            int ours = run;
            long opening = worlds.opening(world);
            long showing = since.applyAsLong(world);
            // Queued: a game's turn over its players is no place for another mod to change them.
            Runnable strike = () -> worlds.run(world, () -> call(ours, opening, showing, kind, at));
            if (!kind.hurts()) {
                strike.run();
            } else if (body.show(LivingBody.Sign.MARK, at)) {
                scheduler.runLater(MARKED, strike);
            }
        }
    }

    /** Whether the switches and the place let this kind strike at all, asked anew each time. */
    private boolean callable(WeatherKind kind, String world) {
        boolean harmful = kind.hurts() || kind.breaksBlocks();
        return kinds.allowed(kind, settings)
                && !(harmful && worlds.main().filter(world::equals).isPresent());
    }

    private void call(int ours, long opening, long showing, WeatherKind kind, Spot at) {
        String world = at.world();
        if (ours != run
                || worlds.opening(world) != opening
                || !shown.apply(world).equals(Optional.of(kind.id()))
                || since.applyAsLong(world) != showing
                || kinds.find(kind.id()).orElse(null) != kind
                || !callable(kind, world)
                || !anyoneNear(at)
                || kind.hurts() && (somebodyUnseen(world) || somebodyWaits(at))) {
            return;
        }
        if (kinds.call(kind, () -> kind.strike().strike(world, at))) {
            struck.offer(new WeatherStruck(world, kind.id(), at));
        }
    }

    /** Somebody who came and has had no turn yet may stand anywhere, in their first minute. */
    private boolean somebodyUnseen(String world) {
        Instant now = clock.now();
        // All are asked, so that each one's time starts at once.
        return !worlds.players(world).stream()
                .filter(player -> holds(player, world, now))
                .toList()
                .isEmpty();
    }

    private boolean holds(PlayerId player, String world, Instant now) {
        Looked turn = looked.get(player);
        if (turn != null && turn.world.equals(world) && !now.isAfter(turn.at.plus(AWAY))) {
            return false;
        }
        Looked first = listed.compute(
                player, (id, was) -> was != null && was.world.equals(world) ? was : new Looked(world, null, now));
        return now.isBefore(first.at.plus(UNSEEN));
    }

    /** Whether a player near this spot is still inside their first minute. */
    private boolean somebodyWaits(Spot at) {
        return stays.values().stream()
                .map(stay -> stay.waiting)
                .anyMatch(waiting -> waiting != null
                        && waiting.world().equals(at.world())
                        && Math.hypot(waiting.x() - at.x(), waiting.z() - at.z()) <= AIMED_WITHIN);
    }

    private static boolean near(Spot head, Spot at, Hazard hazard) {
        return Math.hypot(head.x() - at.x(), head.z() - at.z()) <= hazard.reach
                && Math.abs(head.y() - at.y()) <= hazard.reach + 1;
    }

    private static boolean strike(LivingBody body, Stay stay, Hazard hazard, Instant now) {
        if (now.isBefore(stay.hit.plus(BETWEEN_HITS))) {
            return false;
        }
        stay.hit = now;
        body.strike(hazard.death, HARM);
        return true;
    }

    /** Brings the world's column up to now; null while there is none to be seen. */
    private Column move(LivingBody body, Spot head, Instant now) {
        String world = head.world();
        Column column = columns.get(world);
        // Nobody was here to see it: that one is over.
        if (column == null || column.born != null && now.isAfter(column.stepped.plus(AWAY))) {
            column = new Column();
            columns.put(world, column);
        }
        if (now.isBefore(column.born == null ? column.next : column.stepped.plus(STEP))) {
            return column.at == null ? null : column;
        }
        if (column.born == null) {
            double from = random.getAsDouble() * 2 * Math.PI;
            double aside = (random.getAsDouble() * 2 - 1) * PASSES_WITHIN;
            column.born = now;
            column.taken = 0;
            column.handedIn = NOT_HANDED;
            column.x = head.x() + Math.cos(from) * FROM;
            column.z = head.z() + Math.sin(from) * FROM;
            double toX = head.x() - Math.sin(from) * aside - column.x;
            double toZ = head.z() + Math.cos(from) * aside - column.z;
            column.dx = toX / Math.hypot(toX, toZ);
            column.dz = toZ / Math.hypot(toX, toZ);
        }
        column.stepped = now;
        double gone = Duration.between(column.born, now).toMillis() / 1000.0 * SPEED;
        double x = column.x + column.dx * gone;
        double z = column.z + column.dz * gone;
        // Only loaded ground answers, and asking never loads it.
        OptionalDouble ground = gone > PATH ? OptionalDouble.empty() : body.ground(x, z);
        if (ground.isEmpty()) {
            column.born = null;
            column.at = null;
            column.next = now.plusMillis((long) (NEXT_COLUMN.toMillis() / strength(world, PlanetWeather.TORNADO)));
            return null;
        }
        Spot at = new Spot(world, x, ground.getAsDouble() + 1, z);
        column.at = body.show(LivingBody.Sign.WHIRL, at) ? at : null;
        if (column.at == null) {
            return null;
        }
        for (double ahead : MARKED_AHEAD) {
            double markX = x + column.dx * ahead;
            double markZ = z + column.dz * ahead;
            body.ground(markX, markZ)
                    .ifPresent(y -> body.show(LivingBody.Sign.MARK, new Spot(world, markX, y + 1, markZ)));
        }
        return column;
    }

    /** At most once a second for each column, however often it moves, with one hand-over waiting. */
    private void strip(Column column, LivingBody body, Instant now) {
        String world = column.at.world();
        Instant born = column.born;
        long opening = worlds.opening(world);
        // A world that closed dropped what waited, so only this opening's counts.
        if (now.isBefore(born.plus(YOUNG))
                || now.isBefore(column.stripped.plus(BETWEEN_STRIPS))
                || now.isBefore(column.handed.plus(BETWEEN_STRIPS))
                || column.handedIn == opening && now.isBefore(column.handed.plus(Craters.LOST))) {
            return;
        }
        int ours = run;
        Object mark = new Object();
        column.mark = mark;
        column.handedIn = opening;
        column.handed = now;
        boolean handed = craters.strip(
                column.at,
                HAZARDS.get(PlanetWeather.TORNADO).reach,
                Math.min(LEAVES_A_STEP, LEAVES - column.taken),
                body::ground,
                () -> ours == run
                        && columns.get(world) == column
                        && column.born == born
                        && column.mark == mark
                        && shown.apply(world).equals(Optional.of(PlanetWeather.TORNADO)),
                taken -> {
                    if (column.born == born && column.mark == mark) {
                        column.handedIn = NOT_HANDED;
                        if (taken > 0) {
                            column.taken += taken;
                            column.stripped = clock.now();
                        }
                    }
                });
        if (!handed) {
            column.handedIn = NOT_HANDED;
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

    /** A tornado's column; {@code born} is null between two of them. Only its world's thread touches it. */
    private static final class Column {

        private Instant born;
        private Instant stepped = Instant.EPOCH;
        private Instant stripped = Instant.EPOCH;
        private Instant handed = Instant.EPOCH;
        /** Which hand-over may still take; an older one that runs late does nothing. */
        private Object mark;
        /** The opening of the world that leaves wait to be taken in. */
        private long handedIn = NOT_HANDED;

        private Instant next = Instant.EPOCH;
        private double x;
        private double z;
        private double dx;
        private double dz;
        private Spot at;
        private int taken;
    }

    /** One player's time under such a weather without a break. */
    private static final class Stay {

        private final String world;
        private final String kind;
        private volatile Instant seen;
        /** Where they are while another mod's kind may not be aimed at them yet; read by other worlds' work. */
        private volatile Spot waiting;

        private OptionalLong teleported = OptionalLong.empty();
        /** Since when this player can be hurt, and so knows of the danger; null while they cannot. */
        private Instant warned;

        private Instant hit = Instant.EPOCH;
        private Instant next = Instant.EPOCH;

        /** Seen from the start: the sweep may meet it before anything else is set. */
        private Stay(String world, String kind, Instant seen) {
            this.seen = seen;
            this.world = world;
            this.kind = kind;
        }
    }

    /** The head is null where only the world is known. */
    private record Looked(String world, Spot head, Instant at) {}

    private record Strike(Hazard hazard, Spot at, Instant due, Set<PlayerId> judged) {

        private Strike(Hazard hazard, Spot at, Instant due) {
            this(hazard, at, due, ConcurrentHashMap.newKeySet());
        }
    }
}
