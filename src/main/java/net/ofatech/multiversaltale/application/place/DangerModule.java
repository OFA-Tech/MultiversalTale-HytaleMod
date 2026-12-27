package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.DangerEnded;
import net.ofatech.multiversaltale.domain.event.DangerStarted;
import net.ofatech.multiversaltale.domain.event.PassedOut;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.DangerNow;
import net.ofatech.multiversaltale.domain.model.danger.Exposure;
import net.ofatech.multiversaltale.domain.model.danger.Meters;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.model.danger.Stage;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.DangerRatings;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;
import net.ofatech.multiversaltale.domain.ports.game.HelixCoreOffers;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.ProgressSources;
import net.ofatech.multiversaltale.domain.ports.game.RadiationOffers;
import net.ofatech.multiversaltale.domain.ports.place.DangerTables;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;
import net.ofatech.multiversaltale.domain.ports.place.ZoneTables;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Moves every player's danger meters once a second, and does what full meters do. */
@AutoService(FeatureModule.class)
public final class DangerModule implements FeatureModule {

    /** Share of the breath bar that Hytale takes each second from a player who cannot breathe. */
    private static final double HYTALE_BREATH = 0.06;

    private static final String MOD = "multiversaltale";

    private static final long KEPT = java.time.Duration.ofMinutes(1).toNanos();

    private final Dangers registry;
    private final PlaceExposure exposure;
    private final Bodies bodies;
    private final Zones zones;

    /** After a respawn zones do nothing for this long, or a bed inside one would kill again and again. */
    private static final long QUIET = java.time.Duration.ofSeconds(60).toNanos();

    private final Set<PlayerId> died = ConcurrentHashMap.newKeySet();
    /** What ScienceCore asks about, as of each player's last turn. */
    private final Map<PlayerId, Double> placeRates = new ConcurrentHashMap<>();

    private final Map<PlayerId, Double> suitCovers = new ConcurrentHashMap<>();
    /** Whose radiation meter the next turn empties. */
    // shortcut: a clear of an offline player is forgotten on restart; keep it on disk if addon zones make that matter.
    private final Set<PlayerId> wiped = ConcurrentHashMap.newKeySet();

    private Subscription radiation = () -> {};
    private final Map<PlayerId, Long> respawned = new ConcurrentHashMap<>();
    private Subscription booted = () -> {};
    private Subscription helixCore = () -> {};

    /** Kept while a player is offline and over a restart, so neither heals nor harms. */
    private final Kept<Map<String, Double>> kept =
            new Kept<>("meters", Map.of(), Function.identity(), Function.identity());

    /** A danger id always has a colon, so this cannot be one. */
    private static final String PASSED_OUT = "passedOut";

    private final Map<PlayerId, Map<Danger, Stage>> shown = new ConcurrentHashMap<>();

    private final Set<PlayerId> out = ConcurrentHashMap.newKeySet();
    private volatile PlaceSettings settings;
    private volatile DangerRatings ratings = (player, danger) -> Rating.NORMAL;
    private volatile DangerWarnings warnings = (player, danger, stage) -> {};
    private Subscription leaving = () -> {};
    private Subscription joining = () -> {};
    private final Map<PlayerId, Watched> watched = new ConcurrentHashMap<>();
    private final LongSupplier nanos;
    private Log log;

    private final Map<PlayerId, Map<String, DangerNow>> latest = new ConcurrentHashMap<>();
    private final net.ofatech.multiversaltale.domain.ports.event.EventPublisher events;

    public DangerModule(
            PlaceExposure exposure,
            Bodies bodies,
            Dangers registry,
            Zones zones,
            net.ofatech.multiversaltale.domain.ports.event.EventPublisher events) {
        this(exposure, bodies, registry, zones, events, System::nanoTime);
    }

    DangerModule(
            PlaceExposure exposure,
            Bodies bodies,
            Dangers registry,
            Zones zones,
            net.ofatech.multiversaltale.domain.ports.event.EventPublisher events,
            LongSupplier nanos) {
        this.zones = zones;
        this.nanos = nanos;
        this.events = events;
        this.exposure = exposure;
        this.bodies = bodies;
        this.registry = registry;
    }

    private static Map<String, Double> numbers(Meters meters) {
        Map<String, Double> numbers = new HashMap<>();
        meters.levels().forEach((danger, level) -> numbers.put(danger.id(), level));
        if (meters.passedOut()) {
            numbers.put(PASSED_OUT, 1.0);
        }
        return numbers;
    }

    /** A danger that no mod brings right now is left out, but its number stays kept. */
    private Meters meters(PlayerId player) {
        Map<String, Double> numbers = kept.get(player);
        Map<Danger, Double> levels = new HashMap<>();
        for (Danger danger : registry.all()) {
            Double level = numbers.get(danger.id());
            if (level != null) {
                levels.put(danger, Math.clamp(level, 0, 1));
            }
        }
        return levels.isEmpty() ? Meters.EMPTY : new Meters(levels, numbers.containsKey(PASSED_OUT));
    }

    private void keep(PlayerId player, Meters meters) {
        Map<String, Double> next = new HashMap<>(kept.get(player));
        registry.all().forEach(danger -> next.remove(danger.id()));
        next.remove(PASSED_OUT);
        next.putAll(numbers(meters));
        kept.put(player, Map.copyOf(next));
    }

    void saveKept() {
        kept.save();
    }

    @Override
    public void setup(ModuleContext context) {
        registry.registerOurs();
        bodies.everySecond(this::turn);
        booted = context.events().subscribe(ServerStarted.class, event -> zones.allModsStarted());
        log = context.log();
        leaving = context.events()
                .subscribe(PlayerLeft.class, event -> leave(event.player().id()));
        joining = context.events()
                .subscribe(PlayerJoined.class, event -> join(event.player().id()));
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(DangerWarnings.class).ifPresent(found -> warnings = found);
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            settings = found;
            exposure.useSettings(found);
        });
        context.capabilities().find(PlayerKeep.class).ifPresent(kept::store);
        context.capabilities().find(DangerRatings.class).ifPresent(found -> ratings = found);
        context.capabilities().find(RadiationOffers.class).ifPresent(offers -> radiation = offers.start(forDose()));
        context.capabilities().find(DangerSources.class).ifPresent(registry::sources);
        context.capabilities().find(ProgressSources.class).ifPresent(zones::sources);
        context.capabilities().find(HelixCoreOffers.class).ifPresent(offers -> helixCore = offers.start());
        context.capabilities().find(ZoneTables.class).ifPresent(tables -> zones.start(tables.zones()));
        context.capabilities()
                .find(DangerTables.class)
                .ifPresent(tables -> registry.start(tables.dangers(), danger -> {
                    if (settings != null) {
                        settings.offer(danger);
                    }
                }));
    }

    @Override
    public void shutdown() {
        booted.close();
        helixCore.close();
        radiation.close();
        zones.stop();
        leaving.close();
        joining.close();
        settings = null;
        registry.stop();
    }

    /**
     * Leaving and the turns run on different threads. Only one of them at a time tells about a player, and it holds no
     * lock while it does: listeners are other mods' code and may wait for a world.
     */
    private static final class Watched {
        /** A turn or a leave is telling right now. */
        boolean busy;
        /** The player is not here. */
        boolean left;
        /** A leave nobody has told about yet, also when the player is back already. */
        boolean owesEnd;

        long leftAt;

        synchronized boolean owesEnd() {
            return owesEnd;
        }
    }

    private RadiationOffers.Source forDose() {
        return new RadiationOffers.Source() {
            @Override
            public Optional<Double> millisievertPerDay(PlayerId player) {
                return Optional.ofNullable(placeRates.get(player));
            }

            @Override
            public double suitCover(PlayerId player) {
                return suitCovers.getOrDefault(player, 0.0);
            }

            @Override
            public void cleared(PlayerId player) {
                wiped.add(player);
            }
        };
    }

    private void emptyIfCleared(PlayerId player) {
        if (wiped.remove(player)) {
            Map<String, Double> rest = new HashMap<>(kept.get(player));
            rest.remove(Danger.RADIATION.id());
            kept.put(player, Map.copyOf(rest));
        }
    }

    private void join(PlayerId player) {
        Watched state = watched.get(player);
        if (state != null) {
            synchronized (state) {
                state.left = false;
            }
        }
    }

    private void leave(PlayerId player) {
        forgetTheLongGone();
        registry.forget(player);
        zones.forget(player);
        bodies.forget(player);
        placeRates.remove(player);
        suitCovers.remove(player);
        emptyIfCleared(player);
        Watched state = watched.computeIfAbsent(player, unused -> new Watched());
        latest.remove(player);
        kept.write(player);
        synchronized (state) {
            state.left = true;
            state.owesEnd = true;
            state.leftAt = nanos.getAsLong();
            if (state.busy) {
                return;
            }
            state.busy = true;
        }
        release(player, state);
    }

    /** Tells the ends that are owed, then lets the next one tell. */
    private void release(PlayerId player, Watched state) {
        while (true) {
            synchronized (state) {
                if (!state.owesEnd) {
                    state.busy = false;
                    return;
                }
                state.owesEnd = false;
            }
            latest.remove(player);
            out.remove(player);
            Map<Danger, Stage> before = shown.remove(player);
            if (before != null) {
                before.forEach((danger, stage) -> {
                    if (stage != Stage.NONE) {
                        events.publish(new DangerEnded(player, danger.id()));
                    }
                });
            }
        }
    }

    /** A turn may still come right after a player left, so they are remembered for a while. */
    private void forgetTheLongGone() {
        long now = nanos.getAsLong();
        watched.values().removeIf(state -> {
            synchronized (state) {
                return state.left && !state.busy && now - state.leftAt > KEPT;
            }
        });
    }

    int watched() {
        return watched.size();
    }

    Map<String, DangerNow> now(PlayerId player) {
        return latest.getOrDefault(player, Map.of());
    }

    boolean passedOut(PlayerId player) {
        return meters(player).passedOut();
    }

    private void turn(LivingBody body) {
        PlaceSettings now = settings;
        if (now == null) {
            return;
        }
        PlayerId player = body.player();
        Watched state = watched.computeIfAbsent(player, unused -> new Watched());
        synchronized (state) {
            if (state.left || state.busy) {
                return;
            }
            state.busy = true;
        }
        try {
            turn(body, now, state);
        } finally {
            release(player, state);
        }
    }

    /** A player who left meanwhile is told nothing new, is not hurt and gets no breath. */
    private void turn(LivingBody body, PlaceSettings now, Watched state) {
        if (body.dead()) {
            placeRates.remove(body.player());
            died.add(body.player());
            zones.left(body.player());
            latest.remove(body.player());
            // Death clears every meter, also of dangers no mod brings right now.
            kept.put(body.player(), Map.of());
            update(registry.all(), body, Meters.EMPTY, false, false);
            return;
        }
        if (died.remove(body.player())) {
            respawned.put(body.player(), nanos.getAsLong());
        }
        Suit suit = body.suit().orElse(Suit.NONE);
        suitCovers.put(body.player(), suit.cover(Danger.RADIATION));
        // A switched off danger tells ScienceCore nothing rather than "no radiation".
        Optional<Double> rate =
                registry.speed(now, Danger.RADIATION) > 0 ? exposure.radiationRate(body) : Optional.empty();
        rate.ifPresentOrElse(found -> placeRates.put(body.player(), found), () -> placeRates.remove(body.player()));
        emptyIfCleared(body.player());
        List<Danger> dangers = registry.all();
        Acting acting = acting(dangers, body, suit, now);
        Map<Danger, Double> factors = acting.factors();
        if (state.owesEnd()) {
            // The zones may have noted this player again after the leave had cleared them.
            zones.forget(body.player());
            return;
        }
        Meters.Step step = meters(body.player()).after(dangers, factors, 1);
        double air = factors.getOrDefault(Danger.AIR, 0.0);
        // Before the events, so that a listener who asks gets the new answer.
        remember(body.player(), dangers, step.meters(), factors);
        update(dangers, body, step.meters(), air > 0, acting.starHeat());
        if (state.owesEnd()) {
            return;
        }
        if (air > 0 && air != 1 || acting.needsNoAir()) {
            // Hytale knows nothing of ratings, so who needs no air here gets back what it takes.
            body.addBreath(HYTALE_BREATH * (1 - air));
        }
        step.harm().forEach(body::hurt);
    }

    private void remember(PlayerId player, List<Danger> dangers, Meters meters, Map<Danger, Double> factors) {
        Map<String, DangerNow> found = new HashMap<>();
        for (Danger danger : dangers) {
            double level = meters.of(danger);
            double speed = Math.max(0, factors.getOrDefault(danger, 0.0));
            if (level > 0 || speed > 0) {
                found.put(danger.id(), new DangerNow(meters.stage(danger), level, speed));
            }
        }
        latest.put(player, Map.copyOf(found));
    }

    /** How fast each danger acts on a player now; needsNoAir says the air is bad and their rating spares them. */
    private record Acting(Map<Danger, Double> factors, boolean needsNoAir, boolean starHeat) {}

    private Acting acting(List<Danger> dangers, LivingBody body, Suit suit, PlaceSettings now) {
        boolean allOff = dangers.stream().allMatch(danger -> registry.speed(now, danger) == 0);
        if (allOff || !body.canBeHurt()) {
            zones.left(body.player());
            return new Acting(Map.of(), false, false);
        }
        PlayerId player = body.player();
        // Once a turn and only for what is here: other mods are asked.
        Map<Danger, Rating> asked = new HashMap<>();
        Function<Danger, Rating> rating =
                danger -> asked.computeIfAbsent(danger, unused -> ratings.rating(player, danger.id()));
        Exposure place = exposure.of(body);
        Map<Danger, Double> added = fromOtherMods(dangers, body, suit, rating, now);
        Exposure here = place.plus(added);
        boolean needsNoAir = false;
        Map<Danger, Rating> applied = new HashMap<>();
        for (Danger danger : dangers) {
            double reaches =
                    here.strength(danger) * Exposure.takes(Rating.NORMAL, suit, danger, registry.speed(now, danger));
            if (reaches <= 0) {
                continue;
            }
            Rating found = rating.apply(danger);
            applied.put(danger, found);
            if (found == Rating.STRONGER) {
                // Not how fast the meter would fill: what the power has to work with.
                ratings.exposed(player, danger.id(), Math.min(1, here.strength(danger) * (1 - suit.cover(danger))));
            }
            needsNoAir |= danger.equals(Danger.AIR) && Exposure.takes(found, suit, danger, 1) == 0;
        }
        // A place's radiation is ScienceCore's dose: it still feeds the stronger above, but not our meter.
        return new Acting(
                place.without(Danger.RADIATION)
                        .plus(added)
                        .factors(
                                danger -> applied.getOrDefault(danger, Rating.NORMAL),
                                suit,
                                danger -> registry.speed(now, danger)),
                needsNoAir,
                here.starHeat());
    }

    private Map<Danger, Double> fromOtherMods(
            List<Danger> dangers, LivingBody body, Suit suit, Function<Danger, Rating> rating, PlaceSettings now) {
        Spot head = body.head();
        boolean keptOut = exposure.keptOut(body.player(), head);
        Predicate<Danger> counts = danger -> registry.speed(now, danger) > 0 && !(keptOut && danger.stoppedByRooms());
        Map<String, Double> zoned = quiet(body.player())
                ? Map.of()
                : zones.at(
                        body.player(),
                        head,
                        body::biome,
                        id -> dangers.stream()
                                .anyMatch(danger -> danger.id().equals(id)
                                        && counts.test(danger)
                                        // A zone does act on who is stronger: it feeds their power.
                                        // The suit first, so that other mods are not asked for nothing.
                                        && Exposure.takes(Rating.NORMAL, suit, danger, registry.speed(now, danger)) > 0
                                        && rating.apply(danger) != Rating.IMMUNE));
        Map<Danger, Double> added = new HashMap<>();
        for (Danger danger : dangers) {
            if (counts.test(danger)) {
                double strength =
                        Math.min(1, registry.added(danger, body.player(), head) + zoned.getOrDefault(danger.id(), 0.0));
                if (strength > 0) {
                    added.put(danger, strength);
                }
            }
        }
        return added;
    }

    private boolean quiet(PlayerId player) {
        Long since = respawned.get(player);
        if (since != null && nanos.getAsLong() - since >= QUIET) {
            respawned.remove(player);
            return false;
        }
        return since != null;
    }

    private void update(List<Danger> dangers, LivingBody body, Meters next, boolean noAir, boolean starHeat) {
        PlayerId player = body.player();
        keep(player, next);
        if (!next.passedOut()) {
            out.remove(player);
        } else if (out.add(player)) {
            events.announce(new PassedOut(player));
        }
        Set<Affliction> afflictions = afflictions(dangers, next);
        // Only a star's heat burns; a hot surface is as it was.
        if (starHeat && next.stage(Danger.HEAT) == Stage.HARM) {
            afflictions.add(Affliction.BURNING);
        }
        body.suffer(afflictions);

        Map<Danger, Stage> stages = new HashMap<>();
        for (Danger danger : dangers) {
            stages.put(danger, next.stage(danger));
        }
        // Hytale's own breath bar and drowning show the rest.
        stages.put(Danger.AIR, noAir ? Stage.FIRST_SIGN : Stage.NONE);
        Map<Danger, Stage> before = shown.put(player, stages);
        if (before != null) {
            // A danger that was taken out ends its warning, and is then forgotten.
            before.forEach((danger, stage) -> {
                if (stage != Stage.NONE && !stages.containsKey(danger)) {
                    show(player, danger, Stage.NONE);
                    events.publish(new DangerEnded(player, danger.id()));
                }
            });
        }
        stages.forEach((danger, stage) -> {
            Stage last = before == null ? Stage.NONE : before.getOrDefault(danger, Stage.NONE);
            if (stage != last) {
                show(player, danger, stage);
                if (last == Stage.NONE) {
                    events.publish(new DangerStarted(player, danger.id()));
                } else if (stage == Stage.NONE) {
                    events.publish(new DangerEnded(player, danger.id()));
                }
            }
        });
    }

    private void show(PlayerId player, Danger danger, Stage stage) {
        try {
            warnings.show(player, danger, stage);
        } catch (Throwable e) {
            log.error("The warning of " + danger.id() + " could not be shown", e);
        }
    }

    private static Set<Affliction> afflictions(List<Danger> dangers, Meters meters) {
        Set<Affliction> now = EnumSet.noneOf(Affliction.class);
        if (meters.passedOut()) {
            now.add(Affliction.PASSED_OUT);
        }
        for (Danger danger : dangers) {
            if (meters.stage(danger) == Stage.HARM) {
                danger.effect()
                        .filter(effect -> effect != Affliction.PASSED_OUT)
                        .ifPresent(now::add);
            }
        }
        return now;
    }
}
