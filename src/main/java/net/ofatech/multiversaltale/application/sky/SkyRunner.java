package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.MoonPhaseChanged;
import net.ofatech.multiversaltale.domain.event.SkyEventEnded;
import net.ofatech.multiversaltale.domain.event.SkyEventStarted;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.sky.EclipseKind;
import net.ofatech.multiversaltale.domain.model.sky.EclipseLimits;
import net.ofatech.multiversaltale.domain.model.sky.MoonNow;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.SkyAgenda;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyEventNow;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.sky.SkyStage;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

/** Shows each open world its sky, once a second. */
@AutoService(FeatureModule.class)
public final class SkyRunner implements FeatureModule {

    public static final String RUN = "ofatech.multiversaltale.sky";

    private static final Duration SECOND = Duration.ofSeconds(1);
    private static final double HOUR = 1.0 / 24;

    /** Hytale's night, as a part of the day on each side of midnight. */
    private static final double HALF_NIGHT = 0.2;

    private static final Error NOT_ALLOWED = Error.forbidden("Sky.NotAllowed", "This player may not run sky events");
    private static final Error NO_SKY = Error.unavailable("Sky.Unavailable", "This world has no sky events now");
    private static final Error NO_EVENT = Error.notFound("Sky.UnknownEvent", "This world has no such sky event");
    private static final Error NOTHING = Error.conflict("Sky.Nothing", "No sky event is running here");

    private final SkyEntries entries;
    private final Places places;
    private final OwnWorlds ownWorlds;
    private final WorldClocks clocks;
    private final SkyWorlds worlds;
    private final Messenger messenger;
    private final Translations translations;
    private final Permissions permissions;
    private final EventPublisher events;

    /** By world name. */
    private final Map<String, Sky> skies = new HashMap<>();

    /** The weather we set in each world, so that only that one is ever taken back. */
    private final Map<String, String> ours = new ConcurrentHashMap<>();

    private final Set<String> unknown = ConcurrentHashMap.newKeySet();
    private MoonPhase drawn;
    private SkyModel model;
    private SkyRules rules;
    private Optional<EclipseLimits> limits = Optional.empty();
    private PlaceSettings settings;
    private Log log;

    public SkyRunner(
            SkyEntries entries,
            Places places,
            OwnWorlds ownWorlds,
            WorldClocks clocks,
            SkyWorlds worlds,
            Messenger messenger,
            Translations translations,
            Permissions permissions,
            EventPublisher events) {
        this.entries = entries;
        this.places = places;
        this.ownWorlds = ownWorlds;
        this.clocks = clocks;
        this.worlds = worlds;
        this.messenger = messenger;
        this.translations = translations;
        this.permissions = permissions;
        this.events = events;
    }

    @Override
    public void start(ModuleContext context) {
        log = context.log();
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            settings = found;
            context.scheduler().schedule(SECOND, SECOND, this::turn);
        });
    }

    @Override
    public void shutdown() {
        synchronized (this) {
            skies.clear();
            settings = null;
        }
        List.copyOf(ours.keySet()).forEach(world -> weather(world, Optional.empty(), () -> {}));
    }

    /** Starts an event in the world, on behalf of a player with the right to. */
    public Result<Void> start(PlayerId player, String world, String event) {
        // Asked outside our lock: another mod may be the one that answers.
        if (!permissions.has(player, RUN)) {
            return Result.failure(NOT_ALLOWED);
        }
        synchronized (this) {
            Optional<String> place = placeIn(world);
            Optional<Double> day = day();
            Optional<SkyAgenda> agenda = agenda();
            if (place.isEmpty() || day.isEmpty() || agenda.isEmpty()) {
                return Result.failure(NO_SKY);
            }
            Optional<SkyEvent> wanted =
                    entries.events().find(event).filter(found -> found.places().contains(place.get()));
            if (wanted.isEmpty()) {
                return Result.failure(NO_EVENT);
            }
            skies.computeIfAbsent(world, name -> new Sky(place.get()))
                    .stage
                    .start(agenda.get(), wanted.get(), day.get());
        }
        log.info(player + " started the sky event " + event + " in " + world);
        return Result.success();
    }

    /** Ends what the world's sky shows. */
    public Result<Void> stop(PlayerId player, String world) {
        if (!permissions.has(player, RUN)) {
            return Result.failure(NOT_ALLOWED);
        }
        synchronized (this) {
            Sky sky = skies.get(world);
            if (sky == null || !sky.stage.stop()) {
                return Result.failure(NOTHING);
            }
        }
        log.info(player + " stopped the sky event in " + world);
        return Result.success();
    }

    public synchronized Optional<SkyEventNow> now(String world) {
        return Optional.ofNullable(skies.get(world))
                .flatMap(sky -> sky.stage.shown())
                .map(shown -> new SkyEventNow(
                        shown.event(), SkyModel.time(shown.occurrence().end()), shown.byHand()));
    }

    /** When the event starts next in this world by itself. */
    public synchronized Optional<LocalDateTime> next(String world, String event) {
        return placeIn(world)
                .flatMap(place -> day().flatMap(day -> agenda().flatMap(agenda -> agenda.next(place, event, day))
                        .map(found -> SkyModel.time(found.start()))));
    }

    /** The moon as it is drawn, which only the main world has. */
    public synchronized Optional<MoonNow> moon(String world) {
        return mainModel(world)
                .flatMap(sky -> day().map(day -> new MoonNow(
                        sky.drawnPhase(day),
                        sky.drawnLight(day),
                        Math.abs(day - Math.rint(day)) < HALF_NIGHT,
                        sky.moonAngle(day))));
    }

    public synchronized Optional<LocalDateTime> nextPhase(String world, MoonPhase phase) {
        return mainModel(world)
                .flatMap(sky -> day().flatMap(day -> {
                    OptionalDouble next = sky.nextPhase(phase, day);
                    return next.isPresent() ? Optional.of(SkyModel.time(next.getAsDouble())) : Optional.empty();
                }));
    }

    /** What a player in this world can be told of its sky; empty where there are no sky events. */
    synchronized Optional<Sight> sight(String world) {
        return placeIn(world)
                .flatMap(place -> day().flatMap(day -> model().flatMap(sky -> agenda().map(agenda -> new Sight(
                        day,
                        now(world),
                        entries.events().all().stream()
                                .filter(event -> event.places().contains(place))
                                .sorted(SkyEvent.WINNER_FIRST)
                                .map(event -> new Coming(
                                        event,
                                        agenda.next(place, event.id(), day)
                                                .map(next -> OptionalDouble.of(next.start() - day))
                                                .orElseGet(OptionalDouble::empty)))
                                .toList(),
                        place.equals(SkyEvent.MAIN_WORLD) ? sky.longestWait(EclipseKind.SOLAR) : OptionalDouble.empty(),
                        place.equals(SkyEvent.MAIN_WORLD)
                                ? sky.longestWait(EclipseKind.LUNAR)
                                : OptionalDouble.empty())))));
    }

    /** @param days until it begins by itself; empty if it does not */
    record Coming(SkyEvent event, OptionalDouble days) {}

    /** @param day of the main world, and the longest waits in days */
    record Sight(
            double day,
            Optional<SkyEventNow> now,
            List<Coming> coming,
            OptionalDouble solarWait,
            OptionalDouble lunarWait) {}

    private void turn() {
        List<Runnable> then = new ArrayList<>();
        synchronized (this) {
            if (settings != null) {
                turn(then);
            }
        }
        // Weather, messages and other mods are all reached outside our lock.
        then.forEach(work -> {
            try {
                work.run();
            } catch (RuntimeException e) {
                log.error("The sky could not be shown", e);
            }
        });
    }

    private void turn(List<Runnable> then) {
        Optional<Double> day = day();
        if (day.isEmpty()) {
            return;
        }
        moonTurn(day.get(), then);
        SkyAgenda agenda = agenda().orElseGet(() -> new SkyAgenda(model, List.of(), 0));
        Set<String> ids = new LinkedHashSet<>();
        entries.events().all().forEach(event -> ids.addAll(event.places()));
        skies.values().forEach(sky -> ids.add(sky.place));
        for (String place : ids) {
            Optional<String> world =
                    worldOf(place).filter(name -> clocks.time(name).isPresent());
            world.ifPresent(
                    name -> turn(name, skies.computeIfAbsent(name, unused -> new Sky(place)), agenda, day.get(), then));
        }
        // A closed world starts fresh when it opens again, with the weather of its configuration.
        skies.keySet().removeIf(world -> {
            boolean closed = clocks.time(world).isEmpty();
            if (closed) {
                ours.remove(world);
            }
            return closed;
        });
    }

    private void moonTurn(double day, List<Runnable> then) {
        MoonPhase before = drawn;
        MoonPhase now = model().map(sky -> sky.drawnPhase(day)).orElse(null);
        drawn = now;
        if (before != null && now != null && before != now) {
            then.add(() -> events.publish(new MoonPhaseChanged(before, now)));
        }
    }

    private void turn(String world, Sky sky, SkyAgenda agenda, double day, List<Runnable> then) {
        sky.stage.turn(agenda, sky.place, day).ifPresent(change -> {
            change.ended()
                    .ifPresent(ended -> then.add(() -> events.publish(
                            new SkyEventEnded(world, ended.shown().event(), ended.why()))));
            Optional<SkyEvent> next = change.started().map(SkyStage.Shown::event);
            Optional<String> wanted = next.flatMap(SkyEvent::weather);
            then.add(() -> weather(world, wanted, () -> tell(world, "sky.hidden", next.orElseThrow())));
            change.started()
                    .ifPresent(shown ->
                            then.add(() -> events.publish(new SkyEventStarted(world, shown.event(), shown.byHand()))));
        });
        if (settings.skyNotices()) {
            notice(world, sky, agenda, day, then);
        }
    }

    /** Only the one that will win its moment is announced. */
    private void notice(String world, Sky sky, SkyAgenda agenda, double day, List<Runnable> then) {
        boolean taken = sky.stage
                .shown()
                .filter(shown -> shown.byHand() && shown.occurrence().end() > day + HOUR)
                .isPresent();
        agenda.running(sky.place, day + HOUR).stream()
                .findFirst()
                .filter(soon -> !taken && soon.start() > day && soon.event().warn())
                .filter(soon -> sky.announced.add(soon.event().id() + "@" + soon.start()))
                .ifPresent(soon -> then.add(() -> tell(world, "sky.soon", soon.event())));
    }

    private void tell(String world, String key, SkyEvent event) {
        for (PlayerId player : worlds.players(world)) {
            messenger.send(
                    player,
                    translations
                            .text(player, "multiversaltale." + key)
                            .replace("{event}", translations.text(player, event.name())));
        }
    }

    /** Takes our weather back and shows the wanted one, never touching one that somebody else set. */
    private void weather(String world, Optional<String> wanted, Runnable hidden) {
        worlds.weather(world, weather -> {
            String mine = ours.remove(world);
            if (mine != null && weather.forced().equals(Optional.of(mine))) {
                weather.force(weather.configured());
            }
            wanted.ifPresent(id -> {
                if (!weather.exists(id)) {
                    if (unknown.add(id)) {
                        log.warn("There is no weather " + id + ", so its sky event changes nothing in the sky");
                    }
                } else if (weather.forced().isPresent()) {
                    hidden.run();
                } else {
                    weather.force(wanted);
                    ours.put(world, id);
                }
            });
        });
    }

    /** Empty while the main world has no time yet. */
    private Optional<Double> day() {
        return clocks.mainTime().map(SkyModel::days);
    }

    /** Empty when the sky is left to Hytale, or the mod is not running. */
    private Optional<SkyModel> model() {
        if (settings == null) {
            return Optional.empty();
        }
        return SkySettings.rules(settings).map(now -> {
            Optional<EclipseLimits> found = places.body("multiversaltale:sun")
                    .flatMap(sun -> places.body(SkyEvent.MAIN_WORLD)
                            .flatMap(earth -> places.body("multiversaltale:moon")
                                    .flatMap(moon -> EclipseLimits.of(sun, earth, moon))));
            // The model keeps what it has worked out, so it lives until its inputs change.
            if (model == null || !now.equals(rules) || !found.equals(limits)) {
                rules = now;
                limits = found;
                model = new SkyModel(now, found);
            }
            return model;
        });
    }

    private Optional<SkyModel> mainModel(String world) {
        return worlds.main().filter(world::equals).flatMap(main -> model());
    }

    /** Empty when sky events are off. */
    private Optional<SkyAgenda> agenda() {
        if (settings == null || !settings.skyEvents()) {
            return Optional.empty();
        }
        return model().map(sky -> new SkyAgenda(sky, entries.events().all(), worlds.seed()));
    }

    private Optional<String> worldOf(String place) {
        return place.equals(SkyEvent.MAIN_WORLD)
                ? worlds.main()
                : places.get(place).map(PlaceSheet::worldName).filter(ownWorlds::made);
    }

    private Optional<String> placeIn(String world) {
        if (worlds.main().filter(world::equals).isPresent()) {
            return Optional.of(SkyEvent.MAIN_WORLD);
        }
        return places.in(world).filter(place -> ownWorlds.made(world)).map(PlaceSheet::id);
    }

    private static final class Sky {

        final String place;
        final SkyStage stage = new SkyStage();

        /** shortcut: grows by one line per notice until restart; prune it if a server ever shows that. */
        final Set<String> announced = new HashSet<>();

        Sky(String place) {
            this.place = place;
        }
    }
}
