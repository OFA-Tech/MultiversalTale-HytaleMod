package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.place.CallModule.To;
import net.ofatech.multiversaltale.application.sky.ClockModule;
import net.ofatech.multiversaltale.application.sky.SkyEntries;
import net.ofatech.multiversaltale.application.sky.SkyPanel;
import net.ofatech.multiversaltale.application.sky.SkySettings;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceRules;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.StarMap;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.Claims;
import net.ofatech.multiversaltale.domain.ports.game.DangerRatings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.PlacesDisplay;
import net.ofatech.multiversaltale.domain.ports.game.PlacesScreen;
import net.ofatech.multiversaltale.domain.ports.game.RadiationPace;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.sciencecore.domain.science.Unit;

/** What the Places page shows and does. The /places command does the same in the chat. */
@AutoService(FeatureModule.class)
public final class PlacesModule implements FeatureModule {

    static final String RELOAD = "ofatech.multiversaltale.reload";
    private static final Duration ANSWER_TIME = Duration.ofSeconds(30);

    /** A second click that comes sooner is a double-click, not an answer. */
    private static final Duration READING_TIME = Duration.ofSeconds(1);

    /** In blocks: further than this from where a block's question was asked counts as having left. */
    private static final double AWAY = 3;

    private static final Duration SAME_TEXT = Duration.ofSeconds(5);

    private static final Duration HOLD = Duration.ofSeconds(3);

    /** After this the control was let go outside the page, which the game may not tell us. */
    private static final Duration HOLD_LIMIT = Duration.ofSeconds(6);

    private static final double ZERO_CELSIUS = Unit.CELSIUS.toSi(0);

    private final Places places;
    private final PlaceWorlds worlds;
    private final PlaceExposure exposure;
    private final Travel travel;
    private final ReturnPoints points;
    private final GiveUpModule givingUp;
    private final Survivors survivors;
    private final CallModule calls;
    private final DriftModule drifting;
    private final SkyEntries sky;
    private final SkyPanel skyPanel;
    private final Bodies bodies;
    private final Movers movers;
    private final Permissions permissions;
    private final Translations translations;
    private final Messenger messenger;
    private final Clock clock;
    private final PlacesDisplay display;
    private final Zones zones;
    private final WorldClocks clocks;
    private final SpaceAreas areas;

    private final Map<PlayerId, Screen> open = new ConcurrentHashMap<>();
    private final Map<PlayerId, Question> asked = new ConcurrentHashMap<>();
    private final Map<PlayerId, Told> told = new ConcurrentHashMap<>();

    /** What everyone online wears, as of their last turn. */
    private final Map<PlayerId, Suit> suits = new ConcurrentHashMap<>();

    private volatile PlaceSettings settings;
    private volatile DangerRatings ratings = (player, danger) -> Rating.NORMAL;
    private volatile Optional<RadiationPace> pace = Optional.empty();
    /** Claims of other players' land; null while no claim provider (such as ControlCore) is bound. */
    private volatile Claims claims;

    private Subscription leaving = () -> {};
    private Subscription booted = () -> {};

    public PlacesModule(
            Places places,
            PlaceWorlds worlds,
            PlaceExposure exposure,
            Travel travel,
            ReturnPoints points,
            GiveUpModule givingUp,
            Survivors survivors,
            CallModule calls,
            DriftModule drifting,
            SkyEntries sky,
            SkyPanel skyPanel,
            Bodies bodies,
            Movers movers,
            Permissions permissions,
            Translations translations,
            Messenger messenger,
            Clock clock,
            PlacesDisplay display,
            Zones zones,
            WorldClocks clocks,
            SpaceAreas areas) {
        this.areas = areas;
        this.places = places;
        this.worlds = worlds;
        this.exposure = exposure;
        this.travel = travel;
        this.points = points;
        this.givingUp = givingUp;
        this.survivors = survivors;
        this.calls = calls;
        this.drifting = drifting;
        this.sky = sky;
        this.skyPanel = skyPanel;
        this.bodies = bodies;
        this.movers = movers;
        this.permissions = permissions;
        this.translations = translations;
        this.messenger = messenger;
        this.clock = clock;
        this.display = display;
        this.zones = zones;
        this.clocks = clocks;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
        drifting.landWith(new DriftModule.Landing() {
            @Override
            public CompletableFuture<Boolean> land(PlayerId player, String placeId) {
                return PlacesModule.this.land(player, placeId);
            }

            @Override
            public void closed(PlayerId player, String placeId, boolean allowed) {
                bodyClosed(player, placeId, allowed);
            }
        });
        booted = context.events().subscribe(ServerStarted.class, event -> places.allModsStarted());
        leaving = context.events().subscribe(PlayerLeft.class, event -> {
            PlayerId player = event.player().id();
            open.remove(player);
            asked.remove(player);
            told.remove(player);
            suits.remove(player);
        });
    }

    @Override
    public void start(ModuleContext context) {
        exposure.use(areas::light);
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            settings = found;
            places.setExampleRealm(found.exampleRealm());
            // A change takes effect at once: the Places page, /realm and /places go read it through Places.
            found.onExampleRealmChange(() -> places.setExampleRealm(found.exampleRealm()));
        });
        context.capabilities().find(DangerRatings.class).ifPresent(found -> ratings = found);
        pace = context.capabilities().find(RadiationPace.class);
        claims = context.capabilities().find(Claims.class).orElse(null);
    }

    @Override
    public void shutdown() {
        leaving.close();
        booted.close();
        open.clear();
        settings = null;
    }

    private volatile LaunchBaseModule launchBases;

    private volatile RealmModule realms;

    private volatile Stations stations;

    void stations(Stations module) {
        stations = module;
    }

    /** Adds the realms under their worlds, with the buttons that enter and leave them. */
    void realms(RealmModule module) {
        realms = module;
        travel.onlyWatching(module::isWatching);
        travel.leftLayerWhenMoving(module::leftWorld);
        travel.putThere(drifting::rest);
    }

    /** Adds the buttons that place and remove a launch base, for those who may. */
    void launchBases(LaunchBaseModule bases) {
        launchBases = bases;
    }

    void openPage(PlayerId player) {
        Screen screen = new Screen(player);
        // As in nowFacts: a world that is no place counts as the Earth.
        String standing = movers.feet(player)
                .flatMap(feet -> places.in(feet.world()))
                .map(PlaceSheet::id)
                .orElse(Positions.EARTH);
        List<String> shown = screen.rows(Optional.empty(), off(), "").stream()
                .map(PlacesView.Row::id)
                .toList();
        screen.chosen =
                shown.contains(standing) ? standing : shown.stream().findFirst().orElse("");
        open.put(player, screen);
        display.open(player, screen);
    }

    /** For blocks and items of other mods, which have no page: the player reads what happens in the chat. */
    CompletableFuture<TripEnd> travelFor(PlayerId player, String placeId) {
        Optional<PlaceSheet> place = places.get(placeId);
        return reported(
                player,
                place,
                place.map(found -> trip(player, found, true))
                        .orElseGet(() -> CompletableFuture.completedFuture(TripEnd.UNKNOWN_PLACE)));
    }

    CompletableFuture<TripEnd> goBackFor(PlayerId player) {
        return reported(player, Optional.empty(), travel.back(player));
    }

    CompletableFuture<TripEnd> reported(PlayerId player, Optional<PlaceSheet> place, CompletableFuture<TripEnd> trip) {
        if (!trip.isDone()) {
            tellOnce(player, text(player, "travel.waiting"));
        }
        trip.thenAccept(end -> {
            // Whoever left reads nothing, and must not be noted again.
            if (end != TripEnd.ARRIVED && end != TripEnd.LEFT) {
                tellOnce(player, words(player, place, end == TripEnd.ASKED ? "travel.asked_block" : key(end), end));
            }
        });
        return trip;
    }

    /** A portal calls all the time, so the same words are not said again at once. */
    private void tellOnce(PlayerId player, String text) {
        Instant now = clock.now();
        Told before = told.get(player);
        if (before == null
                || !before.text().equals(text)
                || !now.isBefore(before.at().plus(SAME_TEXT))) {
            told.put(player, new Told(text, now));
            messenger.send(player, text);
        }
    }

    /** The one way to a place, for the page, the command and other mods, so that none skips the question. */
    private CompletableFuture<TripEnd> trip(PlayerId player, PlaceSheet place, boolean fromBlock) {
        return trip(player, place, fromBlock, false, current -> travel.mayTravel(player, current.id()));
    }

    private CompletableFuture<TripEnd> trip(PlayerId player, PlaceSheet place, boolean fromBlock, boolean realm) {
        if (realm) {
            return trip(player, place, fromBlock, true, current -> realms.mayEnter(player, current));
        }
        return trip(player, place, fromBlock, false, current -> travel.mayTravel(player, current.id()));
    }

    private CompletableFuture<TripEnd> trip(
            PlayerId player, PlaceSheet place, boolean fromBlock, boolean realm, Predicate<PlaceSheet> allowed) {
        boolean stays = movers.feet(player)
                .filter(feet -> !feet.world().equals(place.worldName()))
                .isEmpty();
        if (!stays
                && allowed.test(place)
                && !travel.isTravelling(player)
                && !dangers(player, place, false).isEmpty()
                && !answered(player, place, fromBlock)) {
            return CompletableFuture.completedFuture(TripEnd.ASKED);
        }
        return realm ? travel.goToRealm(player, place.id(), allowed) : travel.go(player, place.id());
    }

    String enterOwnLand(PlayerId player, PlaceSheet place) {
        return enterOwnLand(player, place, end -> tell(player, end));
    }

    private String enterOwnLand(PlayerId player, PlaceSheet place, Consumer<Ended> later) {
        if (realms.isWatching(player)) {
            return realms.said(player, "watching");
        }
        if (!realms.mayEnter(player, place)) {
            return realms.said(player, "closed");
        }
        Optional<TripEnd> refused = travel.ownLandEntryRefusal(player);
        if (refused.isPresent()) {
            return text(player, key(refused.get()));
        }
        return follow(
                player,
                trip(player, place, false, true),
                later,
                end -> words(player, Optional.of(place), key(end), end));
    }

    boolean onOwnLand(PlayerId player, String world) {
        return travel.onOwnLand(player, world);
    }

    boolean realmExitOnly(PlayerId player) {
        return travel.realmExitOnly(player);
    }

    CompletableFuture<TripEnd> enterOwnLandFor(PlayerId player, String id) {
        return reported(player, places.get(id), travel.goToRealm(player, id, place -> true));
    }

    /** A pack's portal block or item used {@code MT_EnterRealm {"Realm": id}}. The sheet must say {@code portal: true}. */
    CompletableFuture<TripEnd> enterRealmPortal(PlayerId player, String id, Optional<Spot> block) {
        Optional<PlaceSheet> place = places.get(id);
        if (place.isEmpty()) {
            tellOnce(player, text(player, "portal.unknown"));
            return CompletableFuture.completedFuture(TripEnd.UNKNOWN_PLACE);
        }
        PlaceSheet sheet = place.get();
        if (sheet.realmPlayersMayEnter().isEmpty()) {
            tellOnce(player, text(player, "portal.not_own_land"));
            return CompletableFuture.completedFuture(TripEnd.NOT_ALLOWED);
        }
        if (sheet.realmPortal().orElse(false) == false) {
            tellOnce(player, text(player, "portal.no_portal"));
            return CompletableFuture.completedFuture(TripEnd.NOT_ALLOWED);
        }
        Optional<Spot> spot = spotOf(player, block);
        if (claims != null && spot.isPresent() && !claims.mayUse(player, spot.get())) {
            tellOnce(player, text(player, "portal.claimed"));
            return CompletableFuture.completedFuture(TripEnd.NOT_ALLOWED);
        }
        if (realms.isWatching(player)) {
            tellOnce(player, realms.said(player, "watching"));
            return CompletableFuture.completedFuture(TripEnd.WATCHING);
        }
        Optional<TripEnd> refused = travel.ownLandEntryRefusal(player);
        if (refused.isPresent()) {
            tellOnce(player, text(player, key(refused.get())));
            return CompletableFuture.completedFuture(refused.get());
        }
        Predicate<PlaceSheet> allowed = current -> current.realmPortal().orElse(false);
        return reported(player, Optional.of(sheet), trip(player, sheet, true, true, allowed));
    }

    CompletableFuture<TripEnd> leaveOwnLand(PlayerId player) {
        return travel.leaveRealm(player);
    }

    String leaveOwnLandWithReply(PlayerId player) {
        return leaveOwnLandWithReply(player, end -> tell(player, end));
    }

    private String leaveOwnLandWithReply(PlayerId player, Consumer<Ended> later) {
        return follow(
                player,
                leaveOwnLand(player),
                later,
                end -> end == TripEnd.ARRIVED ? realms.said(player, "back") : text(player, key(end)));
    }

    /** A pack's leave block: goes home the same way {@code /realm leave} does. */
    CompletableFuture<TripEnd> leaveRealmBlock(PlayerId player, Optional<Spot> block) {
        Optional<Spot> spot = spotOf(player, block);
        if (claims != null && spot.isPresent() && !claims.mayUse(player, spot.get())) {
            tellOnce(player, text(player, "portal.claimed"));
            return CompletableFuture.completedFuture(TripEnd.NOT_ALLOWED);
        }
        if (realms.layerOf(player).isPresent()) {
            realms.leaveLayer(player);
            tellOnce(player, text(player, "realm.back"));
            return CompletableFuture.completedFuture(TripEnd.ARRIVED);
        }
        if (!realms.onOwnLand(player)) {
            tellOnce(player, text(player, "realm.none"));
            return CompletableFuture.completedFuture(TripEnd.LEFT);
        }
        // A leave block beside the arrival spot must not send the player straight back; /realm leave has no pause.
        if (travel.tooSoon(player)) {
            return CompletableFuture.completedFuture(TripEnd.TOO_SOON);
        }
        tellOnce(player, text(player, "travel.waiting"));
        return leaveOwnLand(player).thenApply(end -> {
            if (end == TripEnd.ARRIVED) {
                messenger.send(player, text(player, "realm.back"));
            } else {
                tellOnce(player, words(player, Optional.empty(), key(end), end));
            }
            return end;
        });
    }

    /** The block the interaction was used on, falling back to where the player stands. */
    private Optional<Spot> spotOf(PlayerId player, Optional<Spot> block) {
        return block.isPresent() ? block : movers.feet(player);
    }

    /** A player adrift reached the body of this place. */
    CompletableFuture<Boolean> land(PlayerId player, String placeId) {
        return travel.land(player, placeId).thenApply(end -> {
            if (end == TripEnd.ARRIVED) {
                return true;
            }
            if (end == TripEnd.NOT_ALLOWED) {
                bodyClosed(player, placeId, false);
            } else if (end == TripEnd.REFUSED) {
                tellOnce(player, words(player, places.get(placeId), key(end), end));
            } else if (end != TripEnd.LEFT && end != TripEnd.ALREADY_TRAVELLING) {
                bodyClosed(player, placeId, true);
            }
            return false;
        });
    }

    void bodyClosed(PlayerId player, String placeId, boolean allowed) {
        Optional<PlaceSheet> place = places.get(placeId);
        // A place this server lacks has no name to say.
        if (place.isPresent()) {
            String key = allowed ? "travel.not_available_now" : "travel.may_not_land";
            tellOnce(player, words(player, place, key, TripEnd.UNAVAILABLE));
        }
    }

    private String words(PlayerId player, Optional<PlaceSheet> place, String key, TripEnd end) {
        if (end == TripEnd.REFUSED) {
            Optional<String> reason = travel.refusal(player).filter(given -> !given.isBlank());
            if (reason.isPresent()) {
                return reason.get();
            }
        }
        String words = text(
                player,
                key.equals("travel.unavailable") && !permissions.has(player, RELOAD)
                        ? "travel.unavailable_short"
                        : key);
        if (place.isEmpty()) {
            return words;
        }
        words = words.replace("{place}", title(player, place.get()))
                .replace("{reason}", worlds.whyUnavailable(place.get()).orElse("?"));
        return end == TripEnd.ASKED ? words.replace("{dangers}", dangers(player, place.get(), false)) : words;
    }

    String go(PlayerId player, String name) {
        return find(player, name)
                .map(place -> go(player, place, end -> tell(player, end)))
                .orElseGet(() -> text(player, "travel.unknown_place"));
    }

    String back(PlayerId player) {
        return back(player, end -> tell(player, end));
    }

    String backAsSurvivor(PlayerId player) {
        return backAsSurvivor(player, end -> tell(player, end));
    }

    String info(PlayerId player, String name) {
        Optional<PlaceSheet> place = find(player, name);
        if (place.isEmpty()) {
            return text(player, "travel.unknown_place");
        }
        PlacesView.Details details = details(player, place.get());
        List<String> lines = new ArrayList<>();
        lines.add(details.title());
        lines.addAll(details.facts());
        lines.add(details.dangers());
        lines.add(text(player, "places.credit"));
        return String.join("\n", lines);
    }

    /** {@code /places sky}, {@code sky start <event>} or {@code sky stop}. */
    String sky(PlayerId player, String words) {
        String[] parts = words.split("\\s+", 2);
        String action = parts[0].toLowerCase(Locale.ROOT);
        if (words.isEmpty()) {
            return skyPanel.text(player);
        }
        if (action.equals("start") && parts.length > 1) {
            return skyPanel.start(player, parts[1]);
        }
        return action.equals("stop") ? skyPanel.stop(player) : text(player, "sky.usage");
    }

    String reload(PlayerId player) {
        if (!permissions.has(player, RELOAD)) {
            return text(player, "places.reload.not_allowed");
        }
        PlaceCatalog now = places.reload();
        List<PlaceCatalog.Problem> inSkyFiles = sky.reload();
        List<PlaceCatalog.Problem> inZones = zones.reload();
        String done = text(player, "places.reload.done")
                .replace("{n}", String.valueOf(now.places().size()));
        return Stream.of(places.problems(), inSkyFiles, inZones)
                .flatMap(List::stream)
                .map(problem -> "\n" + problem.file() + ": " + problem.reason())
                .collect(Collectors.joining("", done, ""));
    }

    String text(PlayerId player, String key) {
        return translations.text(player, "multiversaltale." + key);
    }

    /** @param later gets the arrival, and any other end that comes after this returned */
    private String go(PlayerId player, PlaceSheet place, Consumer<Ended> later) {
        return follow(
                player, trip(player, place, false), later, end -> words(player, Optional.of(place), key(end), end));
    }

    private String back(PlayerId player, Consumer<Ended> later) {
        return follow(
                player,
                travel.back(player),
                later,
                end -> text(player, end == TripEnd.ARRIVED ? "travel.returned" : key(end)));
    }

    private String backAsSurvivor(PlayerId player, Consumer<Ended> later) {
        return follow(
                player,
                survivors.goBack(player),
                later,
                end -> text(player, end == TripEnd.ARRIVED ? "travel.returned" : key(end))
                        .replace(
                                "{n}",
                                String.valueOf(survivors.minutesLeft(player).orElse(0))));
    }

    private String follow(
            PlayerId player, CompletableFuture<TripEnd> trip, Consumer<Ended> later, Function<TripEnd, String> words) {
        if (trip.isDone()) {
            Ended ended = new Ended(trip.join(), words.apply(trip.join()));
            if (ended.end() == TripEnd.ARRIVED) {
                later.accept(ended);
                return "";
            }
            return ended.text();
        }
        trip.thenAccept(end -> later.accept(new Ended(end, words.apply(end))));
        return text(player, "travel.waiting");
    }

    private void tell(PlayerId player, Ended ended) {
        messenger.send(player, ended.text());
    }

    private static String key(TripEnd end) {
        return "travel." + end.name().toLowerCase(Locale.ROOT);
    }

    /**
     * True if the player was asked about this place and now says yes. On the page and with the command that is trying
     * again after a pause. A block may call as often or as seldom as its mod likes, so there the player has to have left
     * the spot, and then come back or try from elsewhere. A player who was not asked is asked now.
     */
    private boolean answered(PlayerId player, PlaceSheet place, boolean fromBlock) {
        Instant now = clock.now();
        Spot feet = movers.feet(player).orElse(null);
        Question before = asked.get(player);
        if (before == null
                || !before.place().equals(place.id())
                || !now.isBefore(before.at().plus(ANSWER_TIME))) {
            asked.put(player, new Question(place.id(), now, now, feet, false));
            return false;
        }
        if (fromBlock) {
            boolean moved = before.left() || isAway(before.from(), feet);
            return moved && !now.isBefore(before.at().plus(READING_TIME)) && asked.remove(player, before);
        }
        if (now.isBefore(before.last().plus(READING_TIME))) {
            asked.put(player, new Question(place.id(), before.at(), now, before.from(), before.left()));
            return false;
        }
        return asked.remove(player, before);
    }

    private static boolean isAway(Spot from, Spot now) {
        if (from == null || now == null) {
            return false;
        }
        return !from.world().equals(now.world())
                || Math.hypot(Math.hypot(now.x() - from.x(), now.y() - from.y()), now.z() - from.z()) > AWAY;
    }

    private Optional<PlaceSheet> find(PlayerId player, String name) {
        String wanted = plain(name);
        return sorted(player).stream()
                .filter(place -> wanted.equals(plain(place.id()))
                        || wanted.equals(plain(place.id().substring(place.id().indexOf(':') + 1)))
                        || wanted.equals(plain(title(player, place))))
                .findFirst();
    }

    private static String plain(String name) {
        return name.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    private List<PlaceSheet> sorted(PlayerId player) {
        return places.all().stream()
                .sorted(Comparator.comparing((PlaceSheet place) -> title(player, place))
                        .thenComparing(PlaceSheet::id))
                .toList();
    }

    private String title(PlayerId player, PlaceSheet place) {
        return place.title(key -> translations.text(player, key));
    }

    private PlacesView.Details details(PlayerId player, PlaceSheet place) {
        List<String> facts = List.of(
                fact(player, "gravity", place.gravity(), value -> number(value) + " m/s2"),
                fact(player, "pressure", place.pressure(), value -> number(value) + " Pa"),
                fact(player, "air", place.air(), PlacesModule::gases),
                fact(player, "coldest", place.temperatureMin(), PlacesModule::celsius),
                fact(player, "hottest", place.temperatureMax(), PlacesModule::celsius),
                fact(player, "sunlight", place.sunlight(), value -> number(value) + " W/m2"),
                fact(
                        player,
                        "day",
                        place.dayLength(),
                        value -> text(player, "places.days").replace("{n}", number(value))),
                radiation(player, place.radiation()));
        String dangers = dangers(player, place, true, true);
        PlaceSettings now = settings;
        if (now != null && place.dayLength() instanceof Fact.Known<Double>) {
            double days = SkySettings.rules(now)
                    .map(sky -> ClockModule.mainDays(places, place, now.realism(), sky))
                    .orElse(1.0);
            facts = Stream.concat(facts.stream(), longDay(player, days).stream())
                    .toList();
        }
        // Without settings nothing scales a jump, as in ClockModule.
        if (now != null
                && PlaceRules.of(place.gravity(), place.dayLength(), now.realism())
                                .speedScale()
                        > 1) {
            facts = Stream.concat(facts.stream(), Stream.of(text(player, "places.jump")))
                    .toList();
        }
        if (permissions.has(player, RELOAD)) {
            // Admins need it to help a player who was refused.
            facts = Stream.concat(
                            facts.stream(),
                            Stream.of(text(player, "places.permission")
                                    .replace("{permission}", Travel.permissionFor(place.id()))))
                    .toList();
        }
        return new PlacesView.Details(
                title(player, place),
                Stream.of(
                                place.realmPlayersMayEnter().stream().map(ignored -> text(player, "realm.own_land")),
                                facts.stream(),
                                orbitFacts(player, place.id()),
                                nowFacts(player, place.id()))
                        .flatMap(Function.identity())
                        .toList(),
                dangers.isEmpty()
                        ? text(player, "places.dangers.none")
                        : text(player, "places.dangers").replace("{dangers}", dangers));
    }

    /** Why something cannot be used names files and mods, so only an admin's page ever holds it. */
    private String unavailable(PlayerId player, String reason) {
        return permissions.has(player, RELOAD)
                ? text(player, "places.unavailable").replace("{reason}", reason)
                : text(player, "places.unavailable_short");
    }

    /** The places that are switched off by a fault, with why. */
    private Map<String, String> off() {
        return places.problems().stream()
                .filter(problem -> problem.place()
                        .filter(id -> places.get(id).isEmpty()
                                && places.realm(id).isEmpty()
                                && factsOnly().stream()
                                        .noneMatch(body -> body.id().equals(id)))
                        .isPresent())
                .collect(Collectors.toMap(
                        problem -> problem.place().orElseThrow(),
                        PlaceCatalog.Problem::reason,
                        (first, second) -> first));
    }

    private static String shortName(String id) {
        return id.substring(id.indexOf(':') + 1).replace('_', ' ');
    }

    private Stream<String> orbitFacts(PlayerId player, String id) {
        Optional<Orbit> orbit = places.bodies().stream()
                .filter(body -> body.id().equals(id))
                .findFirst()
                .flatMap(SkyBody::orbit);
        return orbit.stream()
                .flatMap(around -> Stream.of(
                        text(player, "places.fact.around") + ": " + name(player, around.around()),
                        fact(player, "distance", around.distance(), value -> number(value) + " km"),
                        fact(
                                player,
                                "round",
                                around.period(),
                                value -> text(player, "places.days").replace("{n}", number(value)))));
    }

    private Map<String, Orbit> orbits() {
        return places.bodies().stream()
                .flatMap(body -> body.orbit().map(orbit -> Map.entry(body.id(), orbit)).stream())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private Map<String, String> parents() {
        return places.bodies().stream()
                .flatMap(body -> body.parent().map(parent -> Map.entry(body.id(), parent)).stream())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** Where a body stands now, seen from where the player is; any world that is no place counts as the Earth. */
    private Stream<String> nowFacts(PlayerId player, String id) {
        PlaceSettings now = settings;
        Optional<SkyRules> sky = now == null ? Optional.empty() : SkySettings.rules(now);
        Optional<LocalDateTime> time = clocks.mainTime();
        Optional<Spot> feet = movers.feet(player);
        Optional<PlaceSheet> at = feet.flatMap(spot -> places.in(spot.world()));
        boolean inSpace = at.filter(PlaceSheet::floating).isPresent();
        Optional<SpaceAreas.Real> real = inSpace ? feet.flatMap(areas::real) : Optional.empty();
        String here = inSpace
                ? real.map(SpaceAreas.Real::body).orElse("")
                : at.map(PlaceSheet::id).orElse(Positions.EARTH);
        // Open space stands nowhere of its own.
        boolean stands = places.bodies().stream().anyMatch(body -> body.id().equals(id))
                && places.get(id).filter(PlaceSheet::floating).isEmpty();
        if (sky.isEmpty() || time.isEmpty() || !stands || !inSpace && id.equals(here)) {
            return Stream.empty();
        }
        Map<String, Orbit> orbits = orbits();
        Positions positions = new Positions(new SkyModel(sky.get(), Optional.empty()), orbits);
        double day = SkyModel.days(time.get());
        Optional<Vec> from = inSpace ? real.map(SpaceAreas.Real::km) : positions.of(here, day);
        Optional<Vec> to = positions.of(id, day);
        if (from.isEmpty() || to.isEmpty()) {
            return Stream.of(text(player, "places.now_unknown"));
        }
        double km = to.get().minus(from.get()).length();
        // Within one planet's family in km, between the circles around the Sun in AU.
        String distance = family(orbits, id).equals(family(orbits, here))
                ? number(km) + " km"
                : text(player, "places.au").replace("{n}", number(km / Unit.ASTRONOMICAL_UNIT.to(Unit.KILOMETRE, 1)));
        String line = text(player, "places.now").replace("{distance}", distance);
        // With no day or night in open space, only the distance says something there.
        return id.equals(Positions.SUN) || inSpace
                ? Stream.of(line)
                : Stream.of(
                        line,
                        text(player, Positions.byDay(from.get(), to.get()) ? "places.seen_day" : "places.seen_night"));
    }

    /** The planet a body belongs to: itself if it goes around the Sun. */
    private static String family(Map<String, Orbit> orbits, String id) {
        Orbit orbit = orbits.get(id);
        return orbit == null || orbit.around().equals(Positions.SUN) ? id : orbit.around();
    }

    private String name(PlayerId player, String id) {
        return places.get(id)
                .map(place -> title(player, place))
                .or(() -> places.bodies().stream()
                        .filter(body -> body.id().equals(id))
                        .findFirst()
                        .map(body -> title(player, body)))
                .orElseGet(() -> shortName(id));
    }

    private List<SkyBody> factsOnly() {
        return places.bodies().stream()
                .filter(body -> places.get(body.id()).isEmpty())
                .toList();
    }

    private String title(PlayerId player, SkyBody body) {
        String title = translations.text(player, body.name());
        return title.equals(body.name()) ? shortName(body.id()) : title;
    }

    private PlacesView.Details details(PlayerId player, SkyBody body) {
        if (body.onlyHolds()) {
            return new PlacesView.Details(title(player, body), List.of(), text(player, "places.facts_only"));
        }
        SkyBody.Surface surface = body.surface();
        List<String> facts = new ArrayList<>(List.of(
                fact(player, "gravity", surface.gravity(), value -> number(value) + " m/s2"),
                fact(player, "pressure", surface.pressure(), value -> number(value) + " Pa"),
                fact(player, "coldest", surface.coldest(), PlacesModule::celsius),
                fact(player, "hottest", surface.hottest(), PlacesModule::celsius)));
        if (surface.dayLength() instanceof Fact.Known<Double>) {
            facts.add(fact(
                    player,
                    "day",
                    surface.dayLength(),
                    value -> text(player, "places.days").replace("{n}", number(value))));
            PlaceSettings now = settings;
            if (now != null) {
                double days = PlaceRules.of(new Fact.Unknown<>("?"), surface.dayLength(), now.realism())
                        .dayScale();
                facts.addAll(longDay(player, days));
            }
        }
        orbitFacts(player, body.id()).forEach(facts::add);
        nowFacts(player, body.id()).forEach(facts::add);
        return new PlacesView.Details(title(player, body), List.copyOf(facts), text(player, "places.facts_only"));
    }

    /** Said from two of the main world's days on; how long that is to play follows the server's day. */
    private List<String> longDay(PlayerId player, double mainDays) {
        if (mainDays < 2) {
            return List.of();
        }
        double minutes = mainDays * clocks.mainDaySeconds() / 60;
        String time = minutes < 120 ? Math.round(minutes) + " min" : Math.round(minutes / 60) + " h";
        return List.of(text(player, "places.long_day").replace("{time}", time));
    }

    /** The real rate, and beside it what it does to the dose bar at today's pace. */
    private String radiation(PlayerId player, Fact<Double> rate) {
        String real = fact(player, "radiation", rate, value -> number(value) + " mSv/day");
        Optional<RadiationPace> now = pace;
        return rate instanceof Fact.Known<Double> known && now.isPresent()
                ? real + ", "
                        + text(player, "places.radiation.game")
                                .replace("{n}", number(now.get().barRate(known.value())))
                : real;
    }

    private <T> String fact(PlayerId player, String name, Fact<T> fact, Function<T, String> words) {
        String label = text(player, "places.fact." + name) + ": ";
        return switch (fact) {
            case Fact.Unknown<T> unknown -> label + text(player, "places.unknown");
            case Fact.Known<T> known ->
                label + words.apply(known.value()) + " ("
                        + known.source()
                                .map(PlacesModule::site)
                                .orElseGet(() ->
                                        text(player, known.gameRule() ? "places.own_rule" : "places.set_by_server"))
                        + ")";
        };
    }

    private static String site(Fact.Source source) {
        String host = URI.create(source.url()).getHost();
        return host == null ? source.id() : host.replaceFirst("^www\\.", "");
    }

    private static String gases(Map<String, Double> shares) {
        return shares.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(gas -> gas.getKey() + " " + number(gas.getValue() * 100) + "%")
                .collect(Collectors.joining(", "));
    }

    private static String celsius(double kelvin) {
        return Math.round(kelvin - ZERO_CELSIUS) + " C";
    }

    private static String number(double value) {
        double size = Math.abs(value);
        if (size != 0 && (size < 0.01 || size >= 1e7)) {
            return String.format(Locale.ROOT, "%.1e", value);
        }
        BigDecimal rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
        return rounded.signum() == 0 ? "0" : rounded.stripTrailingZeros().toPlainString();
    }

    /** The dangers there that the player's suit does not stop fully. */
    private String dangers(PlayerId player, PlaceSheet place, boolean withSwitchedOff) {
        return dangers(player, place, withSwitchedOff, false);
    }

    private String dangers(PlayerId player, PlaceSheet place, boolean withSwitchedOff, boolean rated) {
        PlaceSettings now = settings;
        Map<Danger, Double> factors = exposure.worst(place)
                .factors(danger -> Rating.NORMAL, suits.getOrDefault(player, Suit.NONE), danger -> 1);
        return Danger.OURS.stream()
                .filter(danger -> factors.get(danger) > 0)
                .filter(danger -> withSwitchedOff || isOn(now, danger))
                .map(danger -> translations.text(player, danger.title())
                        + (rated ? mark(player, danger) : "")
                        + (isOn(now, danger) ? "" : " (" + text(player, "places.danger.off") + ")"))
                .collect(Collectors.joining(", "));
    }

    /** Says how the player stands up to it, if not as most do. */
    private String mark(PlayerId player, Danger danger) {
        Rating rating = ratings.rating(player, danger.id());
        return rating == Rating.NORMAL
                ? ""
                : " (" + text(player, "places.rating." + rating.name().toLowerCase(Locale.ROOT)) + ")";
    }

    private static boolean isOn(PlaceSettings settings, Danger danger) {
        return settings != null && settings.speed(danger) > 0;
    }

    private void turn(LivingBody body) {
        suits.put(body.player(), body.suit().orElse(Suit.NONE));
        asked.computeIfPresent(
                body.player(),
                (player, question) -> movers.feet(player)
                                .filter(feet -> isAway(question.from(), feet))
                                .isPresent()
                        ? new Question(question.place(), question.at(), question.last(), question.from(), true)
                        : question);
        Screen screen = open.get(body.player());
        if (screen != null) {
            screen.refresh();
        }
    }

    /** @param from where the player stood when asked, and {@code left} whether they have been away from there */
    private record Question(String place, Instant at, Instant last, Spot from, boolean left) {}

    private record Told(String text, Instant at) {}

    private record Ended(TripEnd end, String text) {}

    private final class Screen implements PlacesScreen {

        private final PlayerId player;
        private volatile String chosen = "";
        private volatile String note = "";
        private volatile boolean done;
        private volatile boolean closed;
        private volatile Instant heldSince;
        private volatile PlacesView shown;
        private volatile Consumer<PlacesView> listener = view -> {};

        private Screen(PlayerId player) {
            this.player = player;
        }

        @Override
        public PlacesView view() {
            PlacesView now = draw();
            shown = now;
            return now;
        }

        @Override
        public void act(String action) {
            heldSince = null;
            switch (action) {
                // Only the place that was shown: a page that lags behind never takes anyone somewhere else.
                case "go" -> {
                    if (shown == null) {
                        view();
                    }
                    places.get(chosen)
                            .ifPresentOrElse(place -> travel(() -> go(player, place, this::ended)), this::refuseGone);
                }
                case "back" -> travel(() -> back(player, this::ended));
                case "return" -> travel(() -> backAsSurvivor(player, this::ended));
                case "call:group" -> note = call(To.GROUP);
                case "call:near" -> note = call(To.NEAR);
                case "auto" -> {
                    boolean on = !calls.isAutomatic(player);
                    calls.automatic(player, on);
                    note = text(player, on ? "space.call.auto_on" : "space.call.auto_off");
                }
                case "reload" -> note = reload(player);
                // Only the realm that was shown.
                case "realm:enter" ->
                    realms.ownLand(chosen)
                            .ifPresentOrElse(
                                    place -> travel(() -> enterOwnLand(player, place, this::ended)),
                                    () -> note = realms.answer(player, realms.ask(player, chosen)));
                case "realm:leave" -> {
                    if (realms.onOwnLand(player)
                            && realms.layerOf(player).filter(chosen::equals).isEmpty()) {
                        travel(() -> leaveOwnLandWithReply(player, this::ended));
                    } else {
                        note = realms.said(player, realms.leave(player) ? "back" : "none");
                    }
                }
                case "realm:watch" -> note = realms.watchAnswer(player, realms.askWatch(player, chosen));
                case "realm:unwatch" ->
                    note = realms.said(player, realms.unwatch(player) ? "unwatched" : "not_watching");
                case "base:place" -> {
                    launchBases.place(player);
                    note = launchBases.working(player);
                }
                case "base:remove" -> {
                    launchBases.remove(player, false);
                    note = launchBases.working(player);
                }
                case "base:remove:confirm" -> {
                    launchBases.confirm(player);
                    note = launchBases.working(player);
                }
                case String stop
                when stop.startsWith("sky:stop:") -> note = skyPanel.stop(player, stop.substring("sky:stop:".length()));
                default -> {
                    if (action.startsWith("sky:start:")) {
                        note = skyPanel.start(player, action.substring("sky:start:".length()));
                    } else {
                        choose(action);
                    }
                }
            }
        }

        @Override
        public void hold(boolean on) {
            if (!on) {
                heldSince = null;
            } else if (heldSince == null || heldTooLong()) {
                heldSince = clock.now();
            }
        }

        @Override
        public void release() {
            Instant since = heldTooLong() ? null : heldSince;
            heldSince = null;
            if (since == null) {
                return;
            }
            if (clock.now().isBefore(since.plus(HOLD))) {
                note = text(player, "places.hold.too_short");
                return;
            }
            GiveUpModule.Answer answer = givingUp.ask(player);
            if (answer == GiveUpModule.Answer.OK) {
                answer = givingUp.confirm(player);
            }
            note = text(
                    player,
                    "space.giveup."
                            + (answer == GiveUpModule.Answer.OK
                                    ? "done"
                                    : answer.name().toLowerCase(Locale.ROOT)));
        }

        @Override
        public void onChange(Consumer<PlacesView> newListener) {
            view();
            listener = newListener;
        }

        @Override
        public void closed() {
            closed = true;
            open.remove(player, this);
        }

        private void refresh() {
            // Redrawing would take the control out of the player's hand.
            if (heldTooLong()) {
                heldSince = null;
                note = text(player, "places.hold.too_long");
            }
            if (heldSince != null) {
                return;
            }
            PlacesView before = shown;
            PlacesView now = view();
            if (!now.equals(before)) {
                listener.accept(now);
            }
        }

        private boolean heldTooLong() {
            Instant since = heldSince;
            return since != null && !clock.now().isBefore(since.plus(HOLD_LIMIT));
        }

        /** The page showed a place that is not there any more. */
        private void refuseGone() {
            if (chosenBody().isPresent()) {
                return;
            }
            shown.details()
                    .ifPresent(was -> note = Optional.ofNullable(off().get(chosen))
                            .filter(reason -> permissions.has(player, RELOAD))
                            .map(reason -> text(player, "travel.unavailable").replace("{reason}", reason))
                            .orElseGet(() -> text(player, "travel.unavailable_short"))
                            .replace("{place}", was.title()));
        }

        /** The trip may end on another thread before this returns, so waiting is noted first. */
        private void travel(Supplier<String> start) {
            String waiting = text(player, "travel.waiting");
            note = waiting;
            String answer = start.get();
            if (!answer.equals(waiting)) {
                note = answer;
            }
        }

        private void ended(Ended trip) {
            if (trip.end() == TripEnd.ARRIVED) {
                done = true;
            }
            if (closed || done) {
                tell(player, trip);
            } else {
                note = trip.text();
            }
        }

        private String call(To to) {
            return text(
                    player,
                    "space.call." + calls.call(player, Optional.of(to)).name().toLowerCase(Locale.ROOT));
        }

        private void choose(String action) {
            String id = action.startsWith("choose:") ? action.substring("choose:".length()) : "";
            if (places.get(id).isPresent()
                    || places.realm(id).isPresent()
                    || off().containsKey(id)
                    || factsOnly().stream().anyMatch(body -> body.id().equals(id))) {
                chosen = id;
                note = "";
            }
        }

        private Optional<PlaceSheet> chosenPlace() {
            return chosenBody().isPresent()
                            || off().containsKey(chosen)
                            || places.realm(chosen).isPresent()
                    ? Optional.empty()
                    : places.get(chosen).or(() -> sorted(player).stream().findFirst());
        }

        private Optional<SkyBody> chosenBody() {
            return factsOnly().stream().filter(body -> body.id().equals(chosen)).findFirst();
        }

        private PlacesView draw() {
            Optional<PlaceSheet> place = chosenPlace();
            place.ifPresent(shownPlace -> chosen = shownPlace.id());
            Optional<String> here = movers.feet(player).map(feet -> feet.world());
            Map<String, String> off = off();
            List<PlacesView.Row> rows =
                    rows(here, off, place.map(PlaceSheet::id).orElse(chosen));
            Optional<SkyBody> body = chosenBody();
            Optional<PlacesView.Details> broken = Optional.ofNullable(off.get(chosen))
                    .map(reason -> new PlacesView.Details(
                            shortName(chosen),
                            permissions.has(player, RELOAD) ? List.of(unavailable(player, reason)) : List.of(),
                            text(player, "places.unavailable_short")));
            Optional<Realm> realm = Optional.ofNullable(realms).flatMap(module -> places.realm(chosen));
            SkyPanel.Part skyNow = skyPanel.part(player);
            // A greyed Go button cannot be pressed to hear why.
            String said = note.isEmpty()
                            && place.filter(each -> !travel.mayTravel(player, each.id()))
                                    .isPresent()
                    ? text(player, "travel.not_allowed")
                    : note;
            return new PlacesView(
                    rows,
                    broken.or(() -> realm.map(each -> realmDetails(player, each)))
                            .or(() -> body.map(each -> details(player, each)))
                            .or(() -> place.map(each -> details(player, each))),
                    skyNow.lines(),
                    stationList(),
                    Stream.of(
                                    buttons(place.map(PlaceSheet::id), here),
                                    realm.map(this::realmButtons).orElse(List.of()),
                                    ownLandButtons(place, realm),
                                    skyNow.buttons())
                            .flatMap(List::stream)
                            .toList(),
                    said,
                    text(player, "places.credit"),
                    survivorReturn(),
                    givingUp.stranded(player),
                    done);
        }

        private Optional<PlacesView.StationList> stationList() {
            Stations available = stations;
            if (available == null) {
                return Optional.empty();
            }
            List<String> names = available.openFor(player).stream()
                    .map(station -> stationName(station.name()))
                    .toList();
            return names.isEmpty()
                    ? Optional.empty()
                    : Optional.of(new PlacesView.StationList(
                            translations.text(player, "multiversaltale.places.stations.heading"), names));
        }

        private String stationName(String saved) {
            String name = saved.replaceAll("\\p{Cc}", " ").strip();
            if (name.isEmpty()) {
                return translations.text(player, "multiversaltale.places.stations.unnamed");
            }
            // Older or hand-edited saves may exceed the limit enforced when a player names a station.
            int limit = Station.MAX_NAME;
            return name.codePointCount(0, name.length()) > limit
                    ? name.substring(0, name.offsetByCodePoints(0, limit)) + "…"
                    : name;
        }

        private List<PlacesView.Row> rows(Optional<String> here, Map<String, String> off, String chosenId) {
            Map<String, String> labels = new HashMap<>();
            Map<String, String> statuses = new HashMap<>();
            Map<String, String> within = new HashMap<>(parents());
            for (PlaceSheet place : places.all()) {
                labels.put(place.id(), title(player, place));
                statuses.put(place.id(), status(place, here));
                place.realmParent().ifPresent(parent -> within.put(place.id(), parent));
            }
            for (SkyBody body : factsOnly()) {
                labels.put(body.id(), title(player, body));
                statuses.put(body.id(), body.onlyHolds() ? "" : text(player, "places.status_facts"));
            }
            RealmModule layers = realms;
            if (layers != null) {
                for (Realm realm : places.realms()) {
                    labels.put(realm.id(), layers.name(player, realm));
                    statuses.put(
                            realm.id(),
                            layers.of(player).filter(realm.id()::equals).isPresent()
                                    ? text(player, "places.here")
                                    : "");
                    within.put(realm.id(), realm.world());
                }
            }
            Map<String, Orbit> orbits = orbits();
            Comparator<String> byName = Comparator.comparing((String id) -> labels.getOrDefault(id, shortName(id)))
                    .thenComparing(Comparator.naturalOrder());
            return Stream.concat(
                            StarMap.order(labels.keySet(), within, orbits, byName).stream(),
                            off.keySet().stream().sorted(byName).map(id -> new StarMap.Entry(id, 0)))
                    .map(entry -> new PlacesView.Row(
                            entry.id(),
                            labels.getOrDefault(entry.id(), shortName(entry.id())),
                            off.containsKey(entry.id())
                                    ? unavailable(player, off.get(entry.id()))
                                    : statuses.get(entry.id()),
                            entry.id().equals(chosenId),
                            entry.depth()))
                    .toList();
        }

        private String status(PlaceSheet place, Optional<String> here) {
            if (here.filter(place.worldName()::equals).isPresent()) {
                return text(player, "places.here");
            }
            if (worlds.isOpening(place)) {
                return text(player, "places.opening");
            }
            return worlds.whyUnavailable(place)
                    .map(reason -> unavailable(player, reason))
                    .orElse("");
        }

        private List<PlacesView.Button> buttons(Optional<String> place, Optional<String> here) {
            List<PlacesView.Button> buttons = new ArrayList<>();
            buttons.add(button(
                    "go",
                    "places.go",
                    place.filter(each -> travel.mayTravel(player, each)).isPresent()));
            buttons.add(
                    button("back", "places.back", here.filter(points::atPlace).isPresent()));
            if (drifting.drift(player).isPresent()) {
                if (calls.hasGroup(player)) {
                    buttons.add(button("call:group", "places.call.group", true));
                }
                buttons.add(button("call:near", "places.call.near", true));
            }
            buttons.add(button("auto", calls.isAutomatic(player) ? "places.auto.on" : "places.auto.off", true));
            LaunchBaseModule bases = launchBases;
            if (bases != null && bases.allowed(player)) {
                buttons.add(button("base:place", "places.base.place", true));
                buttons.add(
                        bases.asked(player)
                                ? button("base:remove:confirm", "places.base.confirm", true)
                                : button("base:remove", "places.base.remove", true));
            }
            if (permissions.has(player, RELOAD)) {
                buttons.add(button("reload", "places.reload", true));
            }
            return List.copyOf(buttons);
        }

        private PlacesView.Details realmDetails(PlayerId viewer, Realm realm) {
            return new PlacesView.Details(realms.name(viewer, realm), List.of(realms.said(viewer, "about")), "");
        }

        private List<PlacesView.Button> realmButtons(Realm realm) {
            boolean inside = realms.layerOf(player).filter(realm.id()::equals).isPresent();
            if (inside) {
                return List.of(button("realm:leave", "realm.button.leave", true));
            }
            Optional<String> watched = realms.watching(player);
            if (watched.isPresent()) {
                return watched.filter(realm.id()::equals).isPresent()
                        ? List.of(button("realm:unwatch", "realm.button.unwatch", true))
                        : List.of();
            }
            PlacesView.Button enter = button("realm:enter", "realm.button.enter", true);
            return realms.mayWatch(player, realm)
                    ? List.of(enter, button("realm:watch", "realm.button.watch", true))
                    : List.of(enter);
        }

        private List<PlacesView.Button> ownLandButtons(Optional<PlaceSheet> place, Optional<Realm> realm) {
            if (realms == null) {
                return List.of();
            }
            List<PlacesView.Button> buttons = new ArrayList<>();
            Optional<String> here = realms.of(player);
            if (realms.onOwnLand(player)
                    && realm.map(Realm::id)
                            .filter(id -> here.filter(id::equals).isPresent())
                            .isEmpty()) {
                buttons.add(button("realm:leave", "realm.button.leave", true));
            }
            place.filter(each -> each.realmPlayersMayEnter().isPresent())
                    .filter(each -> movers.feet(player)
                            .filter(at -> !at.world().equals(each.worldName()))
                            .isPresent())
                    .filter(each -> realms.mayEnter(player, each) && !realms.isWatching(player))
                    .ifPresent(each -> buttons.add(button("realm:enter", "realm.button.enter", true)));
            return buttons;
        }

        private Optional<PlacesView.Button> survivorReturn() {
            OptionalInt left = survivors.minutesLeft(player);
            if (left.isEmpty()) {
                return Optional.empty();
            }
            int minutes = left.getAsInt();
            String label = minutes == 0
                    ? text(player, "places.return")
                    : text(player, "places.return.wait").replace("{n}", String.valueOf(minutes));
            return Optional.of(new PlacesView.Button("return", label, minutes == 0));
        }

        private PlacesView.Button button(String action, String key, boolean enabled) {
            return new PlacesView.Button(action, text(player, key), enabled);
        }
    }
}
