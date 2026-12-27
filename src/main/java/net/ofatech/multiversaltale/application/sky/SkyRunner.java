package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.MoonPhaseChanged;
import net.ofatech.multiversaltale.domain.event.SeasonChanged;
import net.ofatech.multiversaltale.domain.event.SkyEventEnded;
import net.ofatech.multiversaltale.domain.event.SkyEventStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.event.WorldWeatherChanged;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;
import net.ofatech.multiversaltale.domain.model.sky.EclipseKind;
import net.ofatech.multiversaltale.domain.model.sky.EclipseLimits;
import net.ofatech.multiversaltale.domain.model.sky.MoonNow;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.SeasonNow;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SeasonYear;
import net.ofatech.multiversaltale.domain.model.sky.SkyAgenda;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyEventNow;
import net.ofatech.multiversaltale.domain.model.sky.SkyForecast;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.sky.SkyStage;
import net.ofatech.multiversaltale.domain.model.sky.WeatherKind;
import net.ofatech.multiversaltale.domain.model.sky.WeatherNow;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Crops;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler.ScheduledTask;
import net.ofatech.multiversaltale.domain.ports.game.SkyHistory;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.game.SunOffers;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.game.WrittenCalendar;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;
import net.ofatech.sciencecore.domain.science.Constants;

/** Shows each open world its sky, once a second. */
@AutoService(FeatureModule.class)
public final class SkyRunner implements FeatureModule {

    public static final String RUN = "ofatech.multiversaltale.sky.run";

    private static final Duration SECOND = Duration.ofSeconds(1);
    private static final double HOUR = 1.0 / 24;

    /** Hytale's night, as a part of the day on each side of midnight. */
    private static final double HALF_NIGHT = 0.2;

    // Such a tilt gave a place seasons without a set until 2026-12-25; whoever wrote such a sheet is told.
    private static final double SEASON_TILT = 10;
    /** W/m2 where the Earth is. */
    private static final double EARTH_SUNLIGHT = Constants.SUNLIGHT_AT_EARTH;

    private static final String SEASONS = "multiversaltale:four_seasons";

    private static final Error NOT_ALLOWED = Error.forbidden("Sky.NotAllowed", "This player may not run sky events");
    private static final Error NO_SKY = Error.unavailable("Sky.Unavailable", "This world has no sky events now");
    private static final Error NO_EVENT = Error.notFound("Sky.UnknownEvent", "This world has no such sky event");
    private static final Error NOTHING = Error.conflict("Sky.Nothing", "No sky event is running here");
    private static final Error SWITCHED_OFF =
            Error.unavailable("Sky.SwitchedOff", "The admins switched this event off");
    private static final Error NOT_OWN = Error.forbidden("Sky.NotOwn", "Another mod's event of this id is in use");

    private static final String OURS = "multiversaltale";

    /** The most game days a forecast holds. */
    private static final int MOST_DAYS = 100;

    private final SkyEntries entries;
    private final Places places;
    private final OwnWorlds ownWorlds;
    private final WorldClocks clocks;
    private final SkyWorlds worlds;
    private final Messenger messenger;
    private final Translations translations;
    private final Permissions permissions;
    private final EventPublisher events;
    private final Crops crops;

    /** By world name. */
    private final Map<String, Sky> skies = new HashMap<>();

    /** The weather we set in each world, so that only that one is ever taken back. */
    private final Map<String, Mine> ours = new ConcurrentHashMap<>();
    // Read from any thread, so it is what the last turn saw.
    private final Map<String, WeatherNow> seen = new ConcurrentHashMap<>();

    /** Noted on the worlds' threads and told by the turn: listeners are other mods' code. */
    private final Queue<WorldWeatherChanged> changes = new ConcurrentLinkedQueue<>();

    private final Set<String> unknown = ConcurrentHashMap.newKeySet();
    private final Map<String, Show> unshown = new ConcurrentHashMap<>();
    /** How often a weather that will not change is tried. */
    private static final int TRIES = 5;

    private final AtomicLong showings = new AtomicLong();
    private final Set<String> missing = ConcurrentHashMap.newKeySet();
    /** Worlds our solar eclipse shows in, with what is left of the sun; written by the turn, read from any thread. */
    private final Map<String, Double> dimmed = new ConcurrentHashMap<>();

    private Subscription sunlight = () -> {};
    private final Map<String, SeasonNow> seasonSeen = new HashMap<>();
    // Read by the crop rule on a world's thread, so it may not wait for our lock.
    private volatile Optional<SeasonYear> mainYear = Optional.empty();
    private final Map<String, Optional<SeasonYear>> years = new ConcurrentHashMap<>();
    private Optional<WrittenCalendar> calendar = Optional.empty();
    private volatile List<CalendarSeason> written = List.of();
    private boolean calendarBroken;
    private final Failures failures = new Failures();
    private Optional<SkyHistory> history = Optional.empty();
    private MoonPhase drawn;
    private volatile boolean stopped;
    // A search can walk thousands of days, so an answer is kept while it still holds.
    private final Map<String, Found> found = new HashMap<>();
    private SkyModel foundModel;
    private List<SkyEvent> foundEvents;
    private List<Object> foundYear;
    private long foundSeed;
    int searches;
    private SkyModel model;
    private SkyRules rules;
    private Optional<EclipseLimits> limits = Optional.empty();
    private volatile PlaceSettings settings;
    /** The switch as of the last turn: growth may not ask for it. */
    private volatile boolean seasonCrops;

    private Log log;

    private ScheduledTask turning = () -> {};

    public SkyRunner(
            SkyEntries entries,
            Places places,
            OwnWorlds ownWorlds,
            WorldClocks clocks,
            SkyWorlds worlds,
            Messenger messenger,
            Translations translations,
            Permissions permissions,
            EventPublisher events,
            Crops crops) {
        this.crops = crops;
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
        stopped = false;
        calendar = context.capabilities().find(WrittenCalendar.class);
        history = context.capabilities().find(SkyHistory.class);
        // The other sky module may start after us, and the seasons are read right below.
        guard(
                "the sky lists",
                () -> context.capabilities().find(SkyTables.class).ifPresent(entries::start));
        // Before growth can ask: it only ever reads the last answer.
        askWritten();
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            settings = found;
            entries.kinds().offer(found::offerKind);
            synchronized (this) {
                guard("the seasons", () -> years(written));
                guard("the crop switch", () -> seasonCrops = found.seasonCrops());
            }
            turning.cancel();
            turning = context.scheduler().schedule(SECOND, SECOND, this::turn);
        });
        // Last: growth asks at once, and it only reads what is worked out above.
        guard("crop growth", () -> crops.follow(this::growth));
        guard("the sun for other mods", () -> {
            sunlight.close();
            context.capabilities()
                    .find(SunOffers.class)
                    .ifPresent(offers -> sunlight = offers.start(this::sunStrength));
        });
    }

    @Override
    public void shutdown() {
        // Set first: weather already queued for a world looks at it there, before it is forced.
        stopped = true;
        guard("stopping the sky's turn", turning::cancel);
        guard("giving crop growth back", crops::release);
        guard("taking the sun back", () -> sunlight.close());
        Set<String> worlds = new LinkedHashSet<>(ours.keySet());
        synchronized (this) {
            worlds.addAll(skies.keySet());
            skies.clear();
            years.clear();
            seen.clear();
            changes.clear();
            seasonSeen.clear();
            dimmed.clear();
            found.clear();
            settings = null;
            seasonCrops = false;
        }
        // Also worlds where ours is not set yet: what is queued there now may still run before this.
        worlds.forEach(world -> guard("end " + world, () -> weather(world, Optional.empty(), false, () -> {})));
    }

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
            Optional<SkyEvent> wanted = allEvents().stream()
                    .filter(one -> one.id().equals(event))
                    .findFirst()
                    .filter(found -> found.places().contains(place.get()));
            if (wanted.isEmpty()) {
                return Result.failure(NO_EVENT);
            }
            skyOf(world, place.get()).stage.start(agenda.get(), wanted.get(), day.get());
        }
        log.info(player + " started the sky event " + event + " in " + world);
        history.ifPresent(found -> found.started(player, world, event));
        return Result.success();
    }

    /** For the mod that added the event: no player, no permission, only the admins' switches. */
    synchronized Result<Void> startOwn(SkyEvent own, String world) {
        if (settings == null) {
            return Result.failure(NO_SKY);
        }
        if (!entries.events().wins(own)) {
            return Result.failure(NOT_OWN);
        }
        if (!settings.skyEvents() || !settings.skyEvent(own.id())) {
            return Result.failure(SWITCHED_OFF);
        }
        Optional<String> place = placeIn(world);
        Optional<Double> day = day();
        Optional<SkyAgenda> agenda = agenda();
        if (place.isEmpty() || day.isEmpty() || agenda.isEmpty()) {
            return Result.failure(NO_SKY);
        }
        Optional<SkyEvent> wanted = allEvents().stream()
                .filter(one -> one.id().equals(own.id()) && one.places().contains(place.get()))
                .findFirst();
        if (wanted.isEmpty()) {
            return Result.failure(NO_EVENT);
        }
        SkyStage stage = skyOf(world, place.get()).stage;
        if (!stage.startedByHand(own.id())) {
            stage.start(agenda.get(), wanted.get(), day.get());
            log.info("A mod started its sky event " + own.id() + " in " + world);
        }
        return Result.success();
    }

    synchronized Result<Void> stopOwn(SkyEvent own, String world) {
        if (!entries.events().wins(own)) {
            return Result.failure(NOT_OWN);
        }
        Sky sky = skies.get(world);
        return sky != null && sky.stage.stopEvent(own.id()) ? Result.success() : Result.failure(NOTHING);
    }

    public synchronized List<SkyForecast> forecast(String world, int days) {
        return placeIn(world)
                .flatMap(place -> day().flatMap(day -> agenda().map(agenda ->
                        agenda.forecast(place, day, Math.clamp(days, 1, MOST_DAYS)).stream()
                                .map(due -> new SkyForecast(
                                        due.event(),
                                        SkyModel.time(due.start()),
                                        SkyModel.time(due.end()),
                                        due.coveredBy()))
                                .toList())))
                .orElse(List.of());
    }

    /** Ends what the world's sky shows. */
    public Result<Void> stop(PlayerId player, String world) {
        return stop(player, world, SkyStage::stopping, SkyStage::stop);
    }

    /** Stops only what {@code seen} names, so an old page does not stop what came after. */
    public Result<Void> stop(PlayerId player, String world, String seen) {
        return stop(
                player,
                world,
                stage -> stage.shown().map(shown -> shown.occurrence().event().id()),
                stage -> stage.stop(seen));
    }

    private Result<Void> stop(
            PlayerId player, String world, Function<SkyStage, Optional<String>> named, Predicate<SkyStage> stops) {
        if (!permissions.has(player, RUN)) {
            return Result.failure(NOT_ALLOWED);
        }
        Optional<String> event;
        synchronized (this) {
            Sky sky = skies.get(world);
            event = sky == null ? Optional.empty() : named.apply(sky.stage);
            if (sky == null || !stops.test(sky.stage)) {
                return Result.failure(NOTHING);
            }
        }
        log.info(player + " stopped the sky event in " + world);
        // Outside our lock: History tells its listeners at once, and they may ask us something.
        history.ifPresent(found -> event.ifPresent(id -> found.stopped(player, world, id)));
        return Result.success();
    }

    public synchronized Optional<SkyEventNow> now(String world) {
        return Optional.ofNullable(skies.get(world))
                .flatMap(sky -> sky.stage.shown())
                .map(shown -> new SkyEventNow(
                        shown.event(), SkyModel.time(shown.occurrence().end()), shown.byHand()));
    }

    public Optional<WeatherNow> weather(String world) {
        return world == null ? Optional.empty() : Optional.ofNullable(seen.get(world));
    }

    /** The list's events and those the places' sheets ask for, without what is switched off or does not fit. */
    private List<SkyEvent> allEvents() {
        List<SkyEvent> all = new ArrayList<>(entries.events().all());
        places.all()
                .forEach(place -> place.planetWeather()
                        .forEach(weather -> guard(
                                "weather " + weather.kind() + " " + place.id(),
                                () -> event(weather, place).ifPresent(all::add))));
        return all.stream()
                .filter(this::switchedOn)
                .flatMap(event -> fitting(event).stream())
                .toList();
    }

    /** Events of other mods have their own switch; it is made the first time the event is seen. */
    private boolean switchedOn(SkyEvent event) {
        PlaceSettings current = settings;
        Optional<String> mod = entries.events().owner(event.id()).filter(owner -> !owner.equals(OURS));
        if (current == null || mod.isEmpty()) {
            return true;
        }
        guard("the switch of " + event.id(), () -> current.offerEvent(mod.get(), event));
        return current.skyEvent(event.id());
    }

    private Optional<SkyEvent> event(PlanetWeather weather, PlaceSheet place) {
        if (PlanetWeather.known(weather.kind())) {
            return PlanetWeather.METEORS.equals(weather.kind())
                    ? weather.inRealTime(clocks.mainDaySeconds()).event(place)
                    : weather.event(place);
        }
        Optional<WeatherKind> added = asked(weather.kind());
        return added.flatMap(kind -> weather.event(place, kind));
    }

    /** Another mod's kind. That it is missing is said once all mods have added theirs, and again after it came and went. */
    private Optional<WeatherKind> asked(String kind) {
        Optional<WeatherKind> added = entries.kinds().find(kind);
        if (added.isPresent()) {
            missing.remove(kind);
        } else if (entries.serverStarted() && missing.add(kind)) {
            log.warn("No mod added the weather kind " + kind + ", so what asks for it does not happen");
        }
        return added;
    }

    private Optional<SkyEvent> fitting(SkyEvent event) {
        Optional<String> kind = event.kind();
        PlaceSettings current = settings;
        if (kind.isEmpty() || current == null) {
            return Optional.of(event);
        }
        Optional<WeatherKind> added =
                PlanetWeather.known(kind.get()) ? entries.kinds().find(kind.get()) : asked(kind.get());
        if (added.isEmpty() && !PlanetWeather.known(kind.get())) {
            return Optional.empty();
        }
        Set<String> there = event.places().stream()
                .filter(place -> (place.equals(SkyEvent.MAIN_WORLD) ? places.main() : places.get(place))
                        .filter(sheet -> added.map(one -> !one.needsAir() || PlanetWeather.hasAir(sheet.pressure()))
                                .orElseGet(() -> PlanetWeather.problem(kind.get(), sheet.pressure())
                                        .isEmpty()))
                        .isPresent())
                .collect(Collectors.toSet());
        if (!current.weatherKind(kind.get()) || there.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(there.equals(event.places()) ? event : event.withPlaces(there));
    }

    private void look() {
        Collection<String> open = worlds.all();
        seen.keySet().retainAll(open);
        unshown.keySet().retainAll(open);
        open.forEach(world -> guard(
                world,
                () -> worlds.weather(world, weather -> {
                    show(world, weather);
                    look(world, weather.forced());
                })));
    }

    private void look(String world, Optional<String> forced) {
        if (stopped) {
            return;
        }
        Mine mine = ours.get(world);
        WeatherNow now = new WeatherNow(
                forced,
                Optional.ofNullable(mine)
                        .filter(one -> forced.equals(Optional.of(one.weather())))
                        .map(Mine::event));
        WeatherNow before = seen.put(world, now);
        if (before != null && !before.equals(now)) {
            changes.add(new WorldWeatherChanged(world, before, now));
        }
    }

    boolean sunUp(double day) {
        return clocks.sunUp(SkyModel.time(day));
    }

    /** The kind of our weather a world shows right now; empty while anything else covers it. Any thread may ask. */
    Optional<String> shownKind(String world) {
        if (world == null) {
            return Optional.empty();
        }
        Mine mine = ours.get(world);
        WeatherNow now = seen.get(world);
        return mine != null && now != null && now.weather().equals(Optional.of(mine.weather()))
                ? mine.kind()
                : Optional.empty();
    }

    /** A number that changes each time our weather is set anew in a world. */
    long shownSince(String world) {
        Mine mine = ours.get(world);
        return mine == null ? 0 : mine.number();
    }

    boolean startedByHand(String world) {
        Mine mine = world == null ? null : ours.get(world);
        return mine != null && mine.byHand();
    }

    /** When the event starts next in this world by itself. */
    public synchronized Optional<LocalDateTime> next(String world, String event) {
        return placeIn(world)
                .flatMap(place -> day().flatMap(day -> agenda().flatMap(agenda -> {
                    OptionalDouble next = nextStart(agenda, place, event, day);
                    return next.isPresent() ? Optional.of(SkyModel.time(next.getAsDouble())) : Optional.empty();
                })));
    }

    private OptionalDouble nextStart(SkyAgenda agenda, String place, String id, double day) {
        List<SkyEvent> events = allEvents();
        long seed = worlds.seed();
        // All that moves a season: the calendar of another mod and the settings of the year.
        List<Object> year = settings == null
                ? List.of()
                : List.of(written, settings.seasons(), settings.realism(), settings.yearDays());
        if (model != foundModel || seed != foundSeed || !events.equals(foundEvents) || !year.equals(foundYear)) {
            found.clear();
            foundYear = year;
            foundModel = model;
            foundEvents = events;
            foundSeed = seed;
        }
        String key = place + " " + id;
        Found kept = found.get(key);
        if (kept == null || !kept.holds(day)) {
            searches++;
            kept = new Found(
                    day,
                    agenda.next(place, id, day)
                            .map(next -> OptionalDouble.of(next.start()))
                            .orElseGet(OptionalDouble::empty));
            found.put(key, kept);
        }
        return kept.start();
    }

    /** What can be started in a world. */
    synchronized List<SkyEvent> events(String world) {
        return settings == null || !settings.skyEvents()
                ? List.of()
                : placeIn(world)
                        .map(place -> allEvents().stream()
                                .filter(event -> event.places().contains(place))
                                .sorted(SkyEvent.WINNER_FIRST)
                                .toList())
                        .orElse(List.of());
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
    public Optional<SeasonNow> season(String world) {
        List<CalendarSeason> written = this.written;
        synchronized (this) {
            return day().flatMap(day -> year(world, written).map(year -> now(year, day)));
        }
    }

    /**
     * How much faster a crop grew over its last {@code days} days; 1 where no season counts, and for a time that was set
     * back, so that Hytale's own answer stands. Growth asks this on a world's thread under Hytale's asset lock, so it takes
     * no lock and reaches no other mod: it only reads what the start and the turns worked out.
     */
    public double growth(String world, double days) {
        Optional<Double> today = day();
        if (world == null || !seasonCrops || !(days >= 0) || today.isEmpty()) {
            return 1;
        }
        Optional<SeasonYear> year = years.get(world);
        // The main world may get its name only after our start; a world without a year grows as usual until a turn.
        if (year == null && worlds.main().filter(main -> main.equals(world)).isPresent()) {
            year = mainYear;
        }
        if (year == null) {
            return 1;
        }
        return year.map(found -> found.crops(today.get() - days, today.get())).orElse(1.0);
    }

    private static SeasonNow now(SeasonYear year, double day) {
        SeasonYear.Span span = year.at(day);
        long today = (long) Math.floor(day);
        return new SeasonNow(
                year.set(),
                span.season(),
                (int) (today - span.start()) + 1,
                (int) (span.end() - today) - 1,
                year.dayOfYear(today),
                year.number(today));
    }

    /** Asked outside our lock: another mod answers. A failure keeps what it said last. */
    private List<CalendarSeason> askWritten() {
        try {
            written = calendar.isPresent() ? List.copyOf(calendar.get().seasons()) : List.of();
            calendarBroken = false;
        } catch (Throwable e) {
            if (!calendarBroken) {
                calendarBroken = true;
                log.error("The calendar of another mod could not be read", e);
            }
        }
        return written;
    }

    /** The year of every place, open or not, so that growth finds it the moment a world opens. */
    private void years(List<CalendarSeason> written) {
        mainYear = yearOf(SkyEvent.MAIN_WORLD, written);
        worlds.main().ifPresent(main -> years.put(main, mainYear));
        places.all()
                .forEach(place -> guard(
                        "year " + place.worldName(),
                        () -> years.put(place.worldName(), year(place.worldName(), written))));
    }

    private Optional<SeasonYear> year(String world, List<CalendarSeason> written) {
        return placeIn(world).flatMap(place -> yearOf(place, written));
    }

    private Optional<SeasonYear> yearOf(String id, List<CalendarSeason> written) {
        PlaceSettings current = settings;
        if (current == null || !current.seasons() || current.realism() == Realism.OFF) {
            return Optional.empty();
        }
        return Optional.of(id)
                .flatMap(place -> places.body(place).flatMap(body -> {
                    boolean main = place.equals(SkyEvent.MAIN_WORLD);
                    boolean tilted = body.axisTilt() instanceof Fact.Known<Double> tilt && tilt.value() >= SEASON_TILT;
                    String wanted = body.seasons().orElse(main ? SEASONS : null);
                    if (wanted == null && tilted && !place.startsWith("multiversaltale:") && unknown.add(place)) {
                        log.warn(place + " has no seasons: a tilted axis no longer brings them. Add \"seasons\": \""
                                + SEASONS + "\" to its sheet for ours");
                    }
                    Optional<SeasonSet> set = wanted == null
                            ? Optional.empty()
                            : entries.seasons().find(wanted);
                    if (main && !written.isEmpty()) {
                        return Optional.of(SeasonYear.written(written, set));
                    }
                    if (body.seasons().isPresent() && set.isEmpty() && unknown.add(wanted)) {
                        log.warn("There are no seasons " + wanted + ", so " + place + " has none");
                    }
                    // The real sky has Hytale's own year, whatever the setting for a shorter one says.
                    int days = current.realism() == Realism.REAL ? 0 : current.yearDays();
                    return set.map(
                            found -> SeasonYear.of(found, days == 0 ? OptionalInt.empty() : OptionalInt.of(days)));
                }));
    }

    private void seasonTurn(String world, List<CalendarSeason> written, double day, List<Runnable> then) {
        Optional<SeasonYear> year = year(world, written);
        years.put(world, year);
        if (year.isEmpty()) {
            seasonSeen.remove(world);
            return;
        }
        SeasonNow now = now(year.get(), day);
        SeasonNow before = seasonSeen.put(world, now);
        if (before == null || before.season().id().equals(now.season().id())) {
            return;
        }
        then.add(() -> events.publish(new SeasonChanged(world, before, now)));
        // Not after a jump into its middle, or when another calendar or set took over.
        if (settings.skyNotices() && now.day() == 1 && before.set().equals(now.set())) {
            double crops = settings.seasonCrops() ? now.season().crops() : 1;
            String effect = crops > 1 ? "faster" : crops < 1 ? "slower" : "same";
            then.add(() -> tellSeason(world, now, effect));
        }
    }

    private void tellSeason(String world, SeasonNow now, String effect) {
        for (PlayerId player : listeners(world)) {
            messenger.send(
                    player,
                    translations
                                    .text(player, "multiversaltale.sky.season.begins")
                                    .replace(
                                            "{season}",
                                            translations.text(
                                                    player, now.season().name()))
                                    .replace("{days}", String.valueOf(now.day() + now.daysLeft()))
                            + " "
                            + translations.text(player, "multiversaltale.sky.season." + effect));
        }
    }

    Optional<Sight> sight(String world) {
        List<CalendarSeason> written = this.written;
        synchronized (this) {
            return sight(world, written);
        }
    }

    private Optional<Sight> sight(String world, List<CalendarSeason> written) {
        Optional<SeasonNow> season = day().flatMap(day -> year(world, written).map(year -> now(year, day)));
        boolean events = settings != null && settings.skyEvents();
        if (!events && season.isEmpty()) {
            return Optional.empty();
        }
        return placeIn(world)
                .flatMap(place -> day().flatMap(day -> model().map(sky -> {
                    SkyAgenda agenda = agenda().orElseGet(() -> new SkyAgenda(sky, List.of(), 0));
                    boolean main = events && place.equals(SkyEvent.MAIN_WORLD);
                    return new Sight(
                            day,
                            season,
                            events,
                            now(world),
                            Optional.ofNullable(skies.get(world)).flatMap(sky2 -> sky2.stage.showing()),
                            allEvents().stream()
                                    .filter(event -> events && event.places().contains(place))
                                    .sorted(SkyEvent.WINNER_FIRST)
                                    .map(event ->
                                            new Coming(event, until(nextStart(agenda, place, event.id(), day), day)))
                                    .toList(),
                            main ? Optional.of(sky.rules()) : Optional.empty(),
                            main ? sky.longestWait(EclipseKind.SOLAR) : OptionalDouble.empty(),
                            main ? sky.longestWait(EclipseKind.LUNAR) : OptionalDouble.empty());
                })));
    }

    private static OptionalDouble until(OptionalDouble start, double day) {
        return start.isPresent() ? OptionalDouble.of(start.getAsDouble() - day) : OptionalDouble.empty();
    }

    private record Found(double asked, OptionalDouble start) {

        boolean holds(double day) {
            // An answer of never is asked again a day later, as the search reaches one day further by then.
            return day >= asked && day < start.orElse(asked + 1);
        }
    }

    record Coming(SkyEvent event, OptionalDouble days) {}

    /** @param day of the main world, and the longest waits in days */
    record Sight(
            double day,
            Optional<SeasonNow> season,
            boolean events,
            Optional<SkyEventNow> now,
            Optional<String> shown,
            List<Coming> coming,
            Optional<SkyRules> eclipses,
            OptionalDouble solarWait,
            OptionalDouble lunarWait) {}

    private void turn() {
        List<Runnable> then = new ArrayList<>();
        List<CalendarSeason> written = askWritten();
        for (WorldWeatherChanged change = changes.poll(); change != null; change = changes.poll()) {
            WorldWeatherChanged noted = change;
            then.add(() -> events.publish(noted));
        }
        synchronized (this) {
            if (settings != null) {
                // What was queued is already counted as done, so it runs even if a later part fails.
                guard("the worlds", () -> turn(written, then));
            }
        }
        then.add(() -> guard("the weather", this::look));
        // Weather, messages and other mods are all reached outside our lock.
        then.forEach(work -> {
            String what = "show " + work.getClass().getName();
            try {
                work.run();
                failures.worked(what);
            } catch (Throwable e) {
                failures.report(log, what, "The sky could not be shown", e);
            }
        });
    }

    private void turn(List<CalendarSeason> written, List<Runnable> then) {
        Optional<Double> day = day();
        if (day.isEmpty()) {
            return;
        }
        guard("the moon", () -> moonTurn(day.get(), then));
        List<String> open = new ArrayList<>();
        worlds.main().ifPresent(open::add);
        places.all().stream()
                .map(PlaceSheet::worldName)
                .forEach(name -> guard("made " + name, () -> {
                    if (ownWorlds.made(name)) {
                        open.add(name);
                    }
                }));
        open.removeIf(world -> !open(world, false));
        open.forEach(world -> guard("season " + world, () -> seasonTurn(world, written, day.get(), then)));
        guard("the seasons", () -> years(written));
        guard("the crop switch", () -> {
            PlaceSettings current = settings;
            seasonCrops = current != null && current.seasonCrops();
        });
        seasonSeen.keySet().retainAll(open);
        SkyAgenda agenda = agenda().orElseGet(() -> new SkyAgenda(model, List.of(), 0));
        Set<String> ids = new LinkedHashSet<>();
        allEvents().forEach(event -> ids.addAll(event.places()));
        skies.values().forEach(sky -> ids.add(sky.place));
        skies.entrySet().removeIf(entry -> {
            boolean anew = worlds.opening(entry.getKey()) != entry.getValue().opening;
            if (anew) {
                forget(entry.getKey(), entry.getValue(), day.get(), then);
            }
            return anew;
        });
        for (String place : ids) {
            guard(
                    "turn " + place,
                    () -> worldOf(place)
                            .filter(name -> open(name, false))
                            .ifPresent(name -> turn(name, skyOf(name, place), agenda, day.get(), then)));
        }
        // A closed world starts fresh when it opens again, with the weather of its configuration.
        skies.entrySet().removeIf(entry -> {
            boolean closed = !open(entry.getKey(), true);
            if (closed) {
                forget(entry.getKey(), entry.getValue(), day.get(), then);
            }
            return closed;
        });
    }

    /** What a world shows; a world that was loaded anew since the last look starts again. */
    private Sky skyOf(String world, String place) {
        long opening = worlds.opening(world);
        return skies.computeIfAbsent(world, name -> new Sky(place, opening));
    }

    private void forget(String world, Sky sky, double day, List<Runnable> then) {
        ours.remove(world);
        dimmed.remove(world);
        sky.stage.shown().ifPresent(dropped -> {
            SkyStage.Reason why = day < dropped.occurrence().end() ? SkyStage.Reason.STOPPED : SkyStage.Reason.OVER;
            then.add(() -> events.publish(new SkyEventEnded(world, dropped.event(), why)));
        });
    }

    private boolean open(String world, boolean whenUnreadable) {
        try {
            boolean open = clocks.time(world).isPresent();
            failures.worked("open " + world);
            return open;
        } catch (Throwable e) {
            broken("open " + world, e);
            return whenUnreadable;
        }
    }

    /** @param what names the work, so that one that works does not make another's failure news again */
    private void guard(String what, Runnable work) {
        try {
            work.run();
            failures.worked(what);
        } catch (Throwable e) {
            broken(what, e);
        }
    }

    private void broken(String what, Throwable e) {
        failures.report(log, what, "The sky could not be worked out (" + what + ")", e);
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
            boolean byHand = change.started().map(SkyStage.Shown::byHand).orElse(false);
            then.add(() -> weather(world, next, byHand, () -> tell(world, "sky.hidden", next.orElseThrow())));
            change.started()
                    .ifPresent(shown -> then.add(() -> events.publish(new SkyEventStarted(
                            world,
                            shown.event(),
                            shown.byHand(),
                            SkyModel.time(shown.occurrence().start())))));
        });
        dim(world, sky, day);
        double looked = sky.looked;
        sky.looked = day;
        notice(world, sky, agenda, looked, day, then);
    }

    private void dim(String world, Sky sky, double day) {
        sky.stage
                .shown()
                .filter(shown ->
                        sky.place.equals(SkyEvent.MAIN_WORLD) && shown.event().when() == SkyMoment.SOLAR_ECLIPSE)
                .ifPresentOrElse(shown -> dimmed.put(world, 1 - sunCovered(shown, day)), () -> dimmed.remove(world));
    }

    /** One started by hand has no orbit behind it, so it runs as a central one over its own length. */
    private double sunCovered(SkyStage.Shown shown, double day) {
        double start = shown.occurrence().start();
        return shown.byHand()
                ? model.centralSunCovered((day - start) / (shown.occurrence().end() - start))
                : model.sunCovered(day);
    }

    /** How strong the sun is in a world, Earth being 1. Any thread may ask, so it only reads. */
    private double sunStrength(String world) {
        Double eclipsed = dimmed.get(world);
        if (eclipsed != null) {
            return eclipsed;
        }
        return places.in(world)
                .map(place ->
                        place.sunlight() instanceof Fact.Known<Double> light ? light.value() / EARTH_SUNLIGHT : 1.0)
                .orElse(1.0);
    }

    /** Sent when "one hour before" was passed since the last look, so never on the first one. */
    private void notice(String world, Sky sky, SkyAgenda agenda, double looked, double day, List<Runnable> then) {
        // Nobody could be told, so the sky is not searched for what comes.
        if (!settings.skyNotices() && !settings.weatherHurts()) {
            return;
        }
        boolean taken = sky.stage
                .shown()
                .filter(shown -> shown.byHand() && shown.occurrence().end() > day + HOUR)
                .isPresent();
        agenda.running(sky.place, day + HOUR).stream()
                .filter(soon -> !sky.stage.stopped(soon))
                .findFirst()
                .filter(soon -> !sky.stage.continues(soon))
                .filter(soon -> !taken
                        && soon.start() > day
                        && soon.start() - HOUR > looked
                        && soon.event().warn()
                        && (settings.skyNotices() || hurts(soon.event())))
                .ifPresent(soon -> then.add(() -> announce(world, soon.event())));
    }

    /** Only of what will be seen. */
    private void announce(String world, SkyEvent event) {
        worlds.weather(world, weather -> {
            Optional<String> forced = weather.forced();
            boolean seen = event.weather().isEmpty()
                    || weather.exists(event.weather().get())
                            && (!fixed(world, weather)
                                    || ours.containsKey(world)
                                            && forced.get()
                                                    .equals(ours.get(world).weather()));
            if (!seen || stopped) {
                return;
            }
            if (hurts(event)) {
                // Whoever can be hurt is told, whatever their switch for notices says.
                // A roof need not help against another mod's kind.
                boolean ours = event.kind().filter(PlanetWeather::known).isPresent();
                tell(worlds.players(world), ours ? "sky.soon_danger" : "sky.soon_added", event);
            } else {
                tell(world, "sky.soon", event);
            }
        });
    }

    private List<PlayerId> listeners(String world) {
        PlaceSettings current = settings;
        return current == null
                ? List.of()
                : worlds.players(world).stream().filter(current::skyNoticesFor).toList();
    }

    private void tell(String world, String key, SkyEvent event) {
        tell(listeners(world), key, event);
    }

    private boolean hurts(SkyEvent event) {
        PlaceSettings current = settings;
        return current != null
                && event.kind()
                        .filter(kind -> PlanetWeather.hurts(kind)
                                ? current.weatherHurts()
                                : entries.kinds().dangerous(kind, current))
                        .isPresent();
    }

    private void tell(Collection<PlayerId> players, String key, SkyEvent event) {
        for (PlayerId player : players) {
            messenger.send(
                    player,
                    translations
                            .text(player, "multiversaltale." + key)
                            .replace("{event}", translations.text(player, event.name())));
        }
    }

    /** Whether somebody fixed a weather here. A place's own sky, which its world is made with, is nobody's. */
    private boolean fixed(String world, SkyWorlds.Weather weather) {
        Optional<String> own = placeIn(world).flatMap(places::get).map(PlaceSheet::weather);
        return weather.forced()
                .filter(forced -> !(own.equals(Optional.of(forced))
                        && weather.configured().equals(own)))
                .isPresent();
    }

    /** Takes our weather back and shows the wanted one, never touching one that somebody else set. */
    private void weather(String world, Optional<SkyEvent> event, boolean byHand, Runnable hidden) {
        unshown.put(world, new Show(event, byHand, hidden, 0));
        worlds.weather(world, weather -> show(world, weather));
    }

    /** The newest change not yet made: a hand-over to a world can be lost, so the look each second tries it too. */
    private void show(String world, SkyWorlds.Weather weather) {
        Show show = unshown.remove(world);
        if (show == null) {
            return;
        }
        String what = "weather of " + world;
        try {
            show(world, weather, show);
            failures.worked(what);
        } catch (Throwable e) {
            failures.report(log, what, "The weather of " + world + " could not be changed", e);
            if (show.failed() + 1 < TRIES) {
                // Unless something newer is wanted by now.
                unshown.putIfAbsent(world, show.again());
                if (stopped) {
                    // No look follows that would try it. Not waited for: a world that hangs must not hang the stop.
                    guard("end " + world, () -> worlds.weather(world, next -> show(world, next)));
                }
            }
        }
    }

    private void show(String world, SkyWorlds.Weather weather, Show show) {
        Optional<SkyEvent> event = show.event();
        Optional<String> wanted = event.flatMap(SkyEvent::weather);
        Mine mine = ours.get(world);
        if (mine != null && weather.forced().equals(Optional.of(mine.weather()))) {
            weather.force(weather.configured());
        }
        // Only now: what could not be taken back stays ours.
        ours.remove(world);
        wanted.filter(id -> !stopped).ifPresent(id -> {
            if (!weather.exists(id)) {
                if (unknown.add(id)) {
                    log.warn("There is no weather " + id + ", so its sky event changes nothing in the sky");
                }
            } else if (fixed(world, weather)) {
                show.hidden().run();
            } else {
                // Noted first, so that a change that throws half way is still known to be ours.
                ours.put(
                        world,
                        new Mine(
                                id,
                                event.orElseThrow().id(),
                                event.orElseThrow().kind(),
                                show.byHand(),
                                showings.incrementAndGet()));
                weather.force(wanted);
            }
        });
    }

    /** Empty while the main world has no time yet. */
    private Optional<Double> day() {
        try {
            Optional<Double> day = clocks.mainTime().map(SkyModel::days);
            failures.worked("the clock");
            return day;
        } catch (Throwable e) {
            broken("the clock", e);
            return Optional.empty();
        }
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
        return worlds.main().filter(main -> main.equals(world)).flatMap(main -> model());
    }

    /** Empty when sky events are off. */
    private Optional<SkyAgenda> agenda() {
        if (settings == null || !settings.skyEvents()) {
            return Optional.empty();
        }
        return model().map(sky -> new SkyAgenda(sky, allEvents(), worlds.seed(), seasonsAt()));
    }

    /** The season of a place in a night, with each place's year worked out once. */
    private BiFunction<String, Long, Optional<String>> seasonsAt() {
        List<CalendarSeason> calendar = written;
        Map<String, Optional<SeasonYear>> of = new HashMap<>();
        return (place, night) -> of.computeIfAbsent(place, id -> yearOf(id, calendar))
                .map(year -> year.at(night).season().id());
    }

    private Optional<String> worldOf(String place) {
        return place.equals(SkyEvent.MAIN_WORLD)
                ? worlds.main()
                : places.get(place).map(PlaceSheet::worldName).filter(ownWorlds::made);
    }

    private Optional<String> placeIn(String world) {
        if (world == null) {
            return Optional.empty();
        }
        if (worlds.main().filter(main -> main.equals(world)).isPresent()) {
            return Optional.of(SkyEvent.MAIN_WORLD);
        }
        return places.in(world).filter(place -> ownWorlds.made(world)).map(PlaceSheet::id);
    }

    private record Show(Optional<SkyEvent> event, boolean byHand, Runnable hidden, int failed) {

        private Show again() {
            return new Show(event, byHand, hidden, failed + 1);
        }
    }

    private record Mine(String weather, String event, Optional<String> kind, boolean byHand, long number) {}

    private static final class Sky {

        final String place;
        final SkyStage stage = new SkyStage();

        /** shortcut: grows by one line per notice until restart; prune it if a server ever shows that. */
        double looked = Double.NaN;

        private final long opening;

        Sky(String place, long opening) {
            this.opening = opening;
            this.place = place;
        }
    }
}
