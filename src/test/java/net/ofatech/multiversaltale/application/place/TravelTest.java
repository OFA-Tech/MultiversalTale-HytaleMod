package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.api.GhostsApi;
import net.ofatech.multiversaltale.api.GhostsApi.Revived;
import net.ofatech.multiversaltale.api.RealmsApi.Entered;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.ghost.BlockRefusals;
import net.ofatech.multiversaltale.application.ghost.GhostCommand;
import net.ofatech.multiversaltale.application.ghost.GhostModule;
import net.ofatech.multiversaltale.application.ghost.GhostsApiService;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.GhostLeft;
import net.ofatech.multiversaltale.domain.event.PlaceEntered;
import net.ofatech.multiversaltale.domain.event.PlaceEntering;
import net.ofatech.multiversaltale.domain.event.PlaceLeft;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.RealmEntering;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSender;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.game.ActGuards;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.Breathing;
import net.ofatech.multiversaltale.domain.ports.game.Claims;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies;
import net.ofatech.multiversaltale.domain.ports.game.HelixCoreOffers;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.domain.ports.place.ReturnStore;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeRealmPortals;
import net.ofatech.multiversaltale.fakes.FakeRealmViews;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TravelTest {

    private static final Spot HOME = new Spot("default", 1, 64, 2);
    private static final Spot MOON = new Spot("test_moon", 0, 100, 0);
    private static final Spot SPACE = new Spot("test_space", 0, 0, 0);
    private static final Spot SPAWN = new Spot("default", 0, 70, 0);
    private static final Spot MAIN = new Spot("main", 0, 70, 0);
    private static final Spot BED = new Spot("test_moon", 0.5, 100.5, 0.5);
    private static final Cell MAKER = new Cell(0, 100, 0);

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeClock clock = new FakeClock();
    private Consumer<PlayerId> revived = who -> {};
    private Consumer<PlayerId> leftWorld = who -> {};
    private Spot bedLanding;
    private boolean bedReadThrows;
    private final BreathingCache lungs = new BreathingCache();
    private final RecordingLog travelLog = new RecordingLog();
    private Rooms rooms;
    private PlaceAir air;
    private Arrivals roomArrivals;
    private final PlaceAirTest.OneBlockRoom bedBlocks = new PlaceAirTest.OneBlockRoom();
    private final StationsTest.Store stationStore = new StationsTest.Store();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeBody ana = new FakeBody(HOME);
    private final PlayerId player = ana.player();
    private final Store store = new Store();
    private final Hands hands = new Hands();
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private CompletableFuture<Void> opening = CompletableFuture.completedFuture(null);
    private int openings;
    private boolean allowed = true;
    private boolean mayUseClaim = true;
    private boolean fighting;
    private boolean movesOtherwise;
    private Floating.Turn tick;
    private Travel travel;
    private SpaceAreas areas;
    private GhostModule ghosts;
    private RealmsApiService realmsApi;
    private RealmModule realms;
    private ModuleContext context;
    private final Map<String, Predicate<PlayerId>> acts = new HashMap<>();
    private Predicate<GhostBodies.Death> dies;
    private Consumer<GhostBodies.Death> deathInWorldMode;
    private Consumer<GhostBodies.Ghost> ghostTurn;
    private Consumer<PlayerId> lost = who -> {};
    private final AtomicInteger respawns = new AtomicInteger();
    private volatile boolean online = true;
    private volatile boolean inMode;
    /** The player leaves just as the game is asked to respawn them. */
    private volatile boolean leavesNow;
    /** Set to hold the answer of other mods back until the test gives it. */
    private CompletableFuture<Optional<String>> answer;

    private boolean ghostsReleased;
    private TeleportRequests.Rule teleports;
    private Predicate<PlayerId> blocks;
    private boolean guarding;
    /** The fake HelixCoreOffers injected into the context; always non-null so it is available when start() runs. */
    private HelixCoreOffers helixCoreOffers = new HelixCoreOffers() {
        @Override
        public Subscription start() {
            return () -> {};
        }

        @Override
        public boolean answeredFor(UUID body) {
            return false;
        }

        @Override
        public Optional<Double> standing(PlayerId player, String id) {
            standingCallCount++;
            if (standingThrows) {
                throw new RuntimeException("boom");
            }
            return Optional.ofNullable(standingValue);
        }

        @Override
        public Optional<Set<String>> registeredStandings() {
            return helixCoreCanAnswer ? Optional.of(registeredStandings) : Optional.empty();
        }
    };
    /** The standing value the fake returns; null means empty. */
    private Double standingValue;
    /** Whether the fake's standing() throws. */
    private boolean standingThrows;
    /** How many times standing() was called. */
    private int standingCallCount;
    /** Whether the fake says it can answer standing queries (false simulates no HelixCore/too old). */
    private boolean helixCoreCanAnswer;
    /** The standings the fake says are registered; mutable for tests. */
    private Set<String> registeredStandings = Set.of();
    /** The atJoin callback captured from the GhostBodies fake. */
    private Predicate<PlayerId> atJoinCallback;

    private final FakeMessenger messenger = new FakeMessenger();
    private List<PlaceSheet> sheets = List.of(place("test:moon", false), place("test:space", true));
    private List<Realm> layers = List.of();
    private Places places;

    @BeforeEach
    void start() {
        places = Places.withoutOwners(
                () -> new PlaceCatalog(sheets, List.of(), List.of(), Optional.of(place("test:earth", false)), layers));
        rooms = new Rooms(places, clock, Runnable::run);
        rooms.start(settings, travelLog);
        roomArrivals = new Arrivals(clock);
        air = new PlaceAir(places, rooms, roomArrivals);
        DangerModule dangers = new DangerModule(
                new PlaceExposure(places, SettledAir.of(places)),
                turns::add,
                new Dangers(new RecordingLog()),
                NoZones.make(),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        DriftModule drifting = new DriftModule(
                places,
                everyTick -> tick = everyTick,
                new OpenBodies(places, null, null),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        GiveUpModule givingUp = new GiveUpModule(
                turns::add,
                drifting,
                dangers,
                clock,
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        ReturnPoints points = new ReturnPoints(places, turns::add, world -> world.startsWith("test_"));
        PlaceWorlds worlds = new PlaceWorlds(
                places,
                place -> {
                    openings++;
                    return opening;
                },
                new RecordingLog(),
                clock);
        ghosts = new GhostModule(
                new GhostBodies() {
                    @Override
                    public void onDeath(
                            Predicate<Death> becomesGhost, Consumer<Death> entered, Consumer<Death> notedRealm) {
                        deathInWorldMode = notedRealm;
                        dies = death -> {
                            boolean may = becomesGhost.test(death);
                            if (may) {
                                inMode = true;
                                entered.accept(death);
                            }
                            return may;
                        };
                    }

                    @Override
                    public void onLost(Consumer<PlayerId> listener) {
                        lost = listener;
                    }

                    @Override
                    public void everySecond(Consumer<Ghost> turn) {
                        ghostTurn = turn;
                    }

                    @Override
                    public void atJoin(Predicate<PlayerId> wasGhost) {
                        atJoinCallback = wasGhost;
                    }

                    @Override
                    public CompletableFuture<Boolean> revive(PlayerId who, Runnable out) {
                        // One world thread, and only a player still in the mode is respawned.
                        synchronized (respawns) {
                            if (leavesNow) {
                                online = false;
                            }
                            if (!online || !inMode) {
                                return CompletableFuture.completedFuture(false);
                            }
                            inMode = false;
                            out.run();
                            respawns.incrementAndGet();
                            return CompletableFuture.completedFuture(true);
                        }
                    }

                    @Override
                    public boolean online(PlayerId who) {
                        return online;
                    }

                    @Override
                    public void release() {
                        ghostsReleased = true;
                    }
                },
                events,
                events,
                places);
        areas = new SpaceAreas(places, hands, (world, space) -> layout(world), null, null);
        travel = new Travel(
                places,
                areas,
                worlds,
                points,
                givingUp,
                hands,
                (who, node) -> allowed,
                new Bodies() {
                    @Override
                    public void everySecond(Consumer<LivingBody> turn) {
                        turns.add(turn);
                    }

                    @Override
                    public void forget(PlayerId who) {}

                    @Override
                    public void onRevived(Consumer<PlayerId> listener) {
                        revived = listener;
                    }

                    @Override
                    public void onWorldLeft(Consumer<PlayerId> listener) {
                        leftWorld = listener;
                    }

                    @Override
                    public Optional<Spot> ownBedLanding(PlayerId who) {
                        if (bedReadThrows) {
                            throw new IllegalStateException("bed read");
                        }
                        return Optional.ofNullable(bedLanding);
                    }

                    @Override
                    public void refreshRespawnBreathing(PlayerId who) {
                        lungs.askAgain();
                    }
                },
                messenger,
                (who, key) -> key,
                clock,
                scheduler,
                travelLog,
                new EventAsker() {
                    @Override
                    public <E extends DomainEvent> boolean cancelledNow(
                            Class<E> type, Supplier<E> event, Predicate<E> cancelled) {
                        return events.cancelledNow(type, event, cancelled);
                    }

                    @Override
                    public <E extends DomainEvent> CompletableFuture<Optional<String>> ask(
                            Class<E> type, Supplier<E> event, Function<E, Optional<String>> reason) {
                        return answer != null ? answer : events.ask(type, event, reason);
                    }
                },
                events::publish,
                ghosts,
                rooms,
                roomArrivals,
                new Stations(
                        stationStore,
                        null,
                        null,
                        places,
                        worlds,
                        (who, node) -> false,
                        travelLog,
                        events::publish,
                        areas,
                        rooms));
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(PlaceSettings.class, settings);
        offered.put(ReturnStore.class, store);
        offered.put(net.ofatech.multiversaltale.domain.ports.place.PlayerKeep.class, keep);
        offered.put(Claims.class, (Claims) (who, spot) -> mayUseClaim);
        offered.put(Combat.class, (Combat) who -> fighting);
        offered.put(
                net.ofatech.multiversaltale.domain.ports.game.OtherMovement.class,
                (net.ofatech.multiversaltale.domain.ports.game.OtherMovement) who -> movesOtherwise);
        offered.put(ActGuards.class, (ActGuards) (held, reason, wayOut) -> {
            acts.put(wayOut + " " + reason, held);
            return () -> acts.remove(wayOut + " " + reason);
        });
        offered.put(BlockRefusals.class, (BlockRefusals) rule -> {
            blocks = rule;
            return () -> blocks = null;
        });
        offered.put(TeleportRequests.class, (TeleportRequests) rule -> {
            teleports = rule;
            guarding = true;
            return () -> guarding = false;
        });
        if (helixCoreOffers != null) {
            offered.put(HelixCoreOffers.class, helixCoreOffers);
        }
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        context = new ModuleContext(capabilities, null, events, scheduler, null);
        PlacesModule page = new PlacesModule(
                places,
                worlds,
                null,
                travel,
                points,
                givingUp,
                null,
                null,
                drifting,
                null,
                null,
                turns::add,
                hands,
                (who, node) -> allowed,
                (who, key) -> key,
                messenger,
                clock,
                null,
                null,
                null,
                areas);
        realms = new RealmModule(
                places,
                page,
                turns::add,
                hands,
                new FakeSkyWorlds("default"),
                (who, node) -> allowed,
                (who, key) -> key,
                messenger,
                events,
                events::publish,
                scheduler,
                new FakeRealmViews(),
                new FakeRealmPortals(),
                ghosts);
        realmsApi = new RealmsApiService(realms);
        List.of(dangers, drifting, givingUp, points, ghosts, travel).forEach(module -> {
            module.setup(context);
            module.start(context);
        });
    }

    private void wireRealms() {
        realms.setup(context);
        realms.start(context);
    }

    @Test
    void goingSavesThePointBeforeThePlayerMoves() {
        hands.beforeMove = () -> assertThat(store.saved).containsEntry(player, HOME);

        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.ARRIVED);

        assertThat(ana.head).isEqualTo(MOON);
        second();
        assertThat(store.saved).containsEntry(player, HOME);
    }

    @Test
    void aGhostTheGameDoesNotHoldInTheModeIsNoneAnyMore() {
        settings.ghosts = true;
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();

        lost.accept(player);

        assertThat(ghosts.isGhost(player)).isFalse();
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void theAdminsDistanceAndMinutesAreTheOnesAGhostGets() {
        settings.ghosts = true;
        settings.ghostRange = 8;
        settings.ghostMinutes = 1;
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        Spot[] at = {new Spot(HOME.world(), HOME.x() + 9, HOME.y(), HOME.z())};
        boolean[] back = {false};
        GhostBodies.Ghost ghost = new GhostBodies.Ghost() {
            @Override
            public PlayerId player() {
                return player;
            }

            @Override
            public Spot at() {
                return at[0];
            }

            @Override
            public void moveTo(Spot to) {
                at[0] = to;
            }

            @Override
            public void revive(Runnable out) {
                back[0] = true;
                out.run();
            }
        };

        ghostTurn.accept(ghost);
        assertThat(at[0]).isEqualTo(HOME);
        for (int second = 1; second < 59; second++) {
            ghostTurn.accept(ghost);
        }
        assertThat(back[0]).isFalse();
        ghostTurn.accept(ghost);
        assertThat(back[0]).isTrue();
    }

    @Test
    void theButtonBringsAGhostBackAndSaysSoOnce() {
        settings.ghosts = true;
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        MenuModule menu = new MenuModule(null, null, null, null, (who, key) -> key, ghosts);

        assertThat(menu.comeBack(player)).isEqualTo("multiversaltale.ghost.back");
        assertThat(ghosts.isGhost(player)).isFalse();
        assertThat(menu.comeBack(player)).isEqualTo("multiversaltale.ghost.none");
    }

    @Test
    void anotherModBringsAGhostBackAndHearsWhatHappened() {
        settings.ghosts = true;
        List<GhostLeft> told = new ArrayList<>();
        events.subscribe(GhostLeft.class, told::add);
        GhostsApi api = new GhostsApiService(ghosts);

        assertThat(api.revive(player).join()).isEqualTo(Revived.NOT_A_GHOST);
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        online = false;
        assertThat(api.revive(player).join()).isEqualTo(Revived.NOT_ONLINE);
        assertThat(api.isGhost(player)).isTrue();
        assertThat(told).isEmpty();
        online = true;
        assertThat(api.revive(player).join()).isEqualTo(Revived.REVIVED);
        assertThat(api.revive(player).join()).isEqualTo(Revived.NOT_A_GHOST);
        assertThat(api.isGhost(player)).isFalse();
        assertThat(respawns).hasValue(1);
        assertThat(told).containsExactly(new GhostLeft(player));
    }

    @Test
    void whoLeavesAsTheyComeBackStaysAGhost() {
        settings.ghosts = true;
        List<GhostLeft> told = new ArrayList<>();
        events.subscribe(GhostLeft.class, told::add);
        GhostsApi api = new GhostsApiService(ghosts);
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();

        leavesNow = true;
        assertThat(api.revive(player).join()).isEqualTo(Revived.NOT_ONLINE);
        online = true;
        ghosts.comeBack(player);

        assertThat(ghosts.isGhost(player)).isTrue();
        assertThat(told).isEmpty();
        assertThat(respawns).hasValue(0);
    }

    @Test
    void twoWaysBackAtTheSameMomentRespawnOnce() throws Exception {
        settings.ghosts = true;
        List<GhostLeft> told = Collections.synchronizedList(new ArrayList<>());
        events.subscribe(GhostLeft.class, told::add);
        GhostsApi api = new GhostsApiService(ghosts);
        Runnable revive = () -> api.revive(player).join();
        Runnable command = () -> ghosts.comeBack(player);
        ExecutorService two = Executors.newFixedThreadPool(2);
        try {
            for (Runnable other : List.of(revive, command)) {
                for (int round = 0; round < 500; round++) {
                    respawns.set(0);
                    told.clear();
                    assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null)))
                            .isTrue();
                    CyclicBarrier together = new CyclicBarrier(2);
                    List<Future<?>> both = new ArrayList<>();
                    for (Runnable way : List.of(revive, other)) {
                        both.add(two.submit(() -> {
                            together.await(10, TimeUnit.SECONDS);
                            way.run();
                            return null;
                        }));
                    }
                    for (Future<?> each : both) {
                        each.get(10, TimeUnit.SECONDS);
                    }
                    assertThat(respawns).hasValue(1);
                    assertThat(told).hasSize(1);
                }
            }
        } finally {
            two.shutdownNow();
        }
    }

    @Test
    void theCommandBringsAGhostBack() {
        settings.ghosts = true;
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        GhostCommand command = new GhostCommand(ghosts, (who, key) -> key);
        CommandContext context = new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(new PlayerInfo(player, "Ana"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of("return");
            }
        };

        assertThat(command.execute(context).value().text()).contains("multiversaltale.ghost.back");
        assertThat(ghosts.isGhost(player)).isFalse();
    }

    @Test
    void theGhostCommandWithNoActionShowsUsage() {
        settings.ghosts = true;
        GhostCommand command = new GhostCommand(ghosts, (who, key) -> key);
        CommandContext context = new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(new PlayerInfo(player, "Ana"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of("");
            }
        };

        assertThat(command.execute(context).value().text()).contains("multiversaltale.ghost.usage");
    }

    @Test
    void aGhostIsHeldFromActingUntilTheyComeBack() {
        settings.ghosts = true;
        Predicate<PlayerId> held = acts.get("ghost multiversaltale.ghost.held");
        assertThat(held.test(player)).isFalse();

        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        assertThat(held.test(player)).isTrue();

        ghosts.comeBack(player);
        assertThat(held.test(player)).isFalse();
        ghosts.shutdown();
        assertThat(acts).doesNotContainKey("ghost multiversaltale.ghost.held");
    }

    @Test
    void aGhostGoesNowhereAndNoOtherModMovesThem() {
        settings.ghosts = true;
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();

        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.GHOST);
        assertThat(teleports.mayTravel(player, player, HOME.world(), HOME.world()))
                .isFalse();
        assertThat(teleports.reasonFor(player, HOME.world())).contains("multiversaltale.travel.ghost");
        assertThat(ana.head).isEqualTo(HOME);

        ghosts.comeBack(player);
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void ownLandGhostCannotEnterButCanLeaveAndRevivesOnTheOtherSide(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        ownLand(folder);
        settings.ghosts = true;
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        assertThat(travel.goToRealm(player, "test:land", place -> true)).isCompletedWithValue(TripEnd.GHOST);
        assertThat(acts.get("realm multiversaltale.realm.leave_only").test(player))
                .isFalse();
        ghosts.comeBack(player);
        assertThat(travel.goToRealm(player, "test:land", place -> true)).isCompletedWithValue(TripEnd.ARRIVED);

        assertThat(dies.test(new GhostBodies.Death(player, ana.head, false, null)))
                .isTrue();
        assertThat(acts.get("realm multiversaltale.realm.leave_only").test(player))
                .isTrue();
        assertThat(travel.leaveRealm(player)).isCompletedWithValue(TripEnd.ARRIVED);
        ghostTurn.accept(new GhostBodies.Ghost() {
            @Override
            public PlayerId player() {
                return player;
            }

            @Override
            public Spot at() {
                return ana.head;
            }

            @Override
            public void moveTo(Spot to) {
                ana.head = to;
            }

            @Override
            public void revive(Runnable out) {
                ghosts.comeBack(player);
                out.run();
            }
        });

        assertThat(ghosts.isGhost(player)).isFalse();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void ownLandGhostReturningToLifeIsSentHomeOnce(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        ownLand(folder);
        settings.ghosts = true;
        assertThat(travel.goToRealm(player, "test:land", place -> true)).isCompletedWithValue(TripEnd.ARRIVED);
        Spot died = ana.head;
        assertThat(dies.test(new GhostBodies.Death(player, died, false, null))).isTrue();
        second();
        assertThat(ana.head).isEqualTo(died);

        ghosts.comeBack(player);
        revived.accept(player); // Hytale's callback after the respawn controller finishes.
        second();

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(respawns).hasValue(1);
    }

    @Test
    void realmRemovedAfterQueuingAMoveDoesNotMoveThePlayer(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        ownLand(folder);
        hands.moving = new CompletableFuture<>();
        CompletableFuture<TripEnd> trip = travel.goToRealm(player, "test:land", place -> true);
        assertThat(trip).isNotDone();
        sheets = List.of();
        places.reload();
        hands.moving.complete(null);

        assertThat(trip).isCompletedWithValue(TripEnd.FAILED);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(store.saved).isEmpty();
    }

    private void ownLand(java.nio.file.Path folder) {
        sheets = new net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles(
                        Map.of("land.json", """
                                {"id":"test:land","name":"land","realm":{"playersMayEnter":true},
                                 "world":{"terrain":"Land","weather":"Land_Sky"}}
                                """), folder, new RecordingLog())
                .load()
                .places();
        places.reload();
        hands.entrances.put("test_land", new Spot("test_land", 0, 100, 0));
    }

    private void deathRealm(java.nio.file.Path folder) {
        var catalog = new net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles(
                        Map.of("land.json", """
                                {"id":"test:land","name":"land","realm":{"death":{}},
                                 "world":{"terrain":"Land","weather":"Land_Sky"}}
                                """), folder, new RecordingLog())
                .load();
        sheets = Stream.concat(sheets.stream().filter(p -> !p.id().equals("test:land")), catalog.places().stream())
                .toList();
        places.reload();
        hands.entrances.put("test_land", new Spot("test_land", 0, 100, 0));
    }

    private void hiddenLayer() {
        layers = List.of(new Realm("test:veil", "Veil", "multiversaltale:earth", Map.of(), true, false, false));
        places.reload();
    }

    @Test
    void aRefusedTeleportSaysWhatIsWrongWithTheTravellerAndNothingAboutWhereTheyWouldGo() {
        assertThat(teleports.reasonFor(player, "test_moon")).isEmpty();

        allowed = false;

        assertThat(teleports.mayTravel(player, player, "test_moon", "test_moon"))
                .isFalse();
        assertThat(teleports.reasonFor(player, "test_moon")).contains("multiversaltale.travel.not_allowed");
        // Refused only because of the other side: nothing to say.
        assertThat(teleports.mayTravel(player, player, HOME.world(), "test_moon"))
                .isFalse();
        assertThat(teleports.reasonFor(player, HOME.world())).isEmpty();
    }

    @Test
    void aGhostsPowersChangeNoBlock() {
        settings.ghosts = true;
        assertThat(blocks.test(player)).isTrue();

        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        assertThat(blocks.test(player)).isFalse();

        ghosts.shutdown();
        assertThat(blocks).isNull();
        // Ghosts are taken out of the mode when we stop, before the server saves them.
        assertThat(ghostsReleased).isTrue();
    }

    @Test
    void otherModsAreToldWhoEntersAndLeavesAPlace() {
        List<Object> told = new ArrayList<>();
        events.subscribe(PlaceEntered.class, told::add);
        events.subscribe(PlaceLeft.class, told::add);
        second();
        tellOthers();
        assertThat(told).isEmpty();

        ana.head = MOON;
        second();
        second();
        assertThat(told).as("not on the player's turn").isEmpty();
        tellOthers();
        assertThat(told).containsExactly(new PlaceEntered(player, "test:moon"));

        told.clear();
        ana.head = new Spot("test_space", 0, 70, 0);
        second();
        tellOthers();
        assertThat(told).containsExactly(new PlaceLeft(player, "test:moon"), new PlaceEntered(player, "test:space"));

        told.clear();
        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
        tellOthers();
        assertThat(told).containsExactly(new PlaceLeft(player, "test:space"));
    }

    private void tellOthers() {
        scheduler.entries.stream()
                .filter(entry -> !entry.cancelled && entry.delay.isZero())
                .forEach(entry -> {
                    entry.cancelled = true;
                    entry.work.run();
                });
    }

    @Test
    void refusedBeforeAnythingHappens() {
        assertThat(go("test:nowhere")).isCompletedWithValue(TripEnd.UNKNOWN_PLACE);

        allowed = false;
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.NOT_ALLOWED);

        allowed = true;
        fighting = true;
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.IN_FIGHT);

        fighting = false;
        ana.head = MOON;
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.ALREADY_THERE);

        assertThat(openings).isZero();
        assertThat(store.saved).isEmpty();
    }

    @Test
    void anAdminCanAllowTravelInFights() {
        fighting = true;
        settings.travelInFights = true;

        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.ARRIVED);
        nextMinute();
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void aFightThatStartsWhileWaitingStopsTheTrip() {
        opening = new CompletableFuture<>();
        var trip = go("test:moon");
        fighting = true;

        opening.complete(null);

        assertThat(trip).isCompletedWithValue(TripEnd.IN_FIGHT);
        stayedHome();
    }

    @Test
    void onlyOneTripAtATime() {
        opening = new CompletableFuture<>();
        var first = go("test:moon");

        assertThat(go("test:space")).isCompletedWithValue(TripEnd.ALREADY_TRAVELLING);
        assertThat(first).isNotDone();

        opening.complete(null);
        assertThat(first).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void aWorldThatOpensTooLateMovesNobody() {
        opening = new CompletableFuture<>();
        var trip = go("test:moon");
        assertThat(scheduler.entries.getLast().delay).hasSeconds(30);

        scheduler.runAll();
        assertThat(trip).isCompletedWithValue(TripEnd.STILL_OPENING);
        opening.complete(null);

        stayedHome();
        assertThat(hands.moves).isZero();
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void aMoveThatNeverEndsLetsThePlayerGo() {
        hands.moving = new CompletableFuture<>();
        var trip = go("test:moon");

        scheduler.runAll();

        assertThat(trip).isCompletedWithValue(TripEnd.FAILED);
        stayedHome();
    }

    @Test
    void aMoveThatSucceedsAfterTheLimitStillHasAWayBack() {
        hands.moving = new CompletableFuture<>();
        go("test:moon");
        scheduler.runAll();
        second();
        assertThat(store.saved).isEmpty();

        hands.moving.complete(null);
        second();

        assertThat(ana.head).isEqualTo(MOON);
        assertThat(store.saved).containsEntry(player, HOME);
    }

    @Test
    void everyFailureLeavesNothingBehind() {
        opening = CompletableFuture.failedFuture(new IllegalStateException("broken"));
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.UNAVAILABLE);
        stayedHome();

        opening = CompletableFuture.completedFuture(null);
        clock.now = clock.now.plusSeconds(10);
        hands.entrances.remove("test_moon");
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.NO_SAFE_SPOT);
        stayedHome();

        hands.entrances.put("test_moon", MOON);
        clock.now = clock.now.plusSeconds(10);
        store.works = false;
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.NOT_SAVED);
        assertThat(hands.moves).isZero();
        stayedHome();

        store.works = true;
        hands.moving = CompletableFuture.failedFuture(new IllegalStateException("no"));
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.FAILED);
        stayedHome();

        hands.broken = true;
        assertThat(go("test:moon")).isCompletedWithValue(TripEnd.FAILED);
        stayedHome();
    }

    @Test
    void loggingOutWhileWaitingEndsTheTrip() {
        opening = new CompletableFuture<>();
        var trip = go("test:moon");

        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
        assertThat(trip).isCompletedWithValue(TripEnd.LEFT);
        opening.complete(null);

        assertThat(hands.moves).isZero();
        stayedHome();
    }

    @Test
    void aDeadPlayerIsNotMoved() {
        opening = new CompletableFuture<>();
        var trip = go("test:moon");
        ana.dead = true;

        opening.complete(null);

        assertThat(trip).isCompletedWithValue(TripEnd.FAILED);
        ana.dead = false;
        stayedHome();
    }

    @Test
    void arrivingStartsAShortWaitAndFailingDoesNot() {
        go("test:moon");
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.TOO_SOON);

        clock.now = clock.now.plusSeconds(5);
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void landingOnTheEarthTakesThemBackWhereTheyLeftIt() {
        assertThat(travel.land(player, "test:earth")).isCompletedWithValue(TripEnd.NOT_AWAY);
        go("test:moon");
        nextMinute();
        allowed = false;

        assertThat(travel.land(player, "test:earth")).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void backGoesToTheSavedPointAndNeedsNoPermission() {
        go("test:moon");
        nextMinute();
        allowed = false;

        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.ARRIVED);

        assertThat(ana.head).isEqualTo(HOME);
        second();
        assertThat(store.saved).isEmpty();
    }

    @Test
    void backTriesTheNextWayWhenOneFails() {
        go("test:moon");
        nextMinute();
        hands.nearWorks = false;
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(SPAWN);

        nextMinute();
        go("test:moon");
        nextMinute();
        hands.entrances.remove("default");
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(MAIN);
    }

    @Test
    void backWithoutAPointGoesToTheMainWorld() {
        ana.head = MOON;

        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.ARRIVED);

        assertThat(ana.head).isEqualTo(MAIN);
    }

    @Test
    void aFailedWayBackKeepsThePoint() {
        go("test:moon");
        nextMinute();
        hands.moving = CompletableFuture.failedFuture(new IllegalStateException("no"));

        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.FAILED);
        second();

        assertThat(store.saved).containsEntry(player, HOME);
    }

    @Test
    void backIsRefusedAtHomeInAFightAndWhileStranded() {
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.NOT_AWAY);

        go("test:space");
        nextMinute();
        fighting = true;
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.IN_FIGHT);

        fighting = false;
        tick.take(new FakeFloatingBody(player), 1 / 30.0);
        for (int i = 0; i < 10; i++) {
            second();
        }
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.STRANDED);
    }

    @Test
    void aReloadWithoutThePlaceSendsItsPlayersBackAtOnce() {
        go("test:moon");
        second();
        fighting = true;
        allowed = false;

        close("test:moon");
        second();

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(messenger.textsTo(player)).containsExactly("multiversaltale.travel.closed");
        second();
        assertThat(store.saved).isEmpty();
        assertThat(hands.moves).isEqualTo(2);
    }

    @Test
    void theStrandedAreStillTakenInByABodyTheyReach() {
        go("test:space");
        nextMinute();
        tick.take(new FakeFloatingBody(player), 1 / 30.0);
        for (int i = 0; i < 10; i++) {
            second();
        }
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.STRANDED);

        assertThat(travel.land(player, "test:moon")).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void aClosedPlaceSendsStrandedPlayersBackToo() {
        go("test:space");
        nextMinute();
        tick.take(new FakeFloatingBody(player), 1 / 30.0);
        for (int i = 0; i < 10; i++) {
            second();
        }
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.STRANDED);

        close("test:space");
        second();

        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aReloadMovesNobodyFromOpenPlacesOrOrdinaryWorlds() {
        close("test:space");
        second();
        assertThat(ana.head).isEqualTo(HOME);

        go("test:moon");
        second();
        second();
        assertThat(ana.head).isEqualTo(MOON);
        assertThat(hands.moves).isEqualTo(1);
    }

    @Test
    void aFailedWayOutOfAClosedPlaceIsTriedAgainAfterAWhile() {
        go("test:moon");
        nextMinute();
        close("test:moon");
        hands.moving = CompletableFuture.failedFuture(new IllegalStateException("no"));
        second();
        second();
        assertThat(hands.moves).isEqualTo(2);
        assertThat(store.saved).containsEntry(player, HOME);

        hands.moving = CompletableFuture.completedFuture(null);
        clock.now = clock.now.plusSeconds(10);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void theDeadLeaveAClosedPlaceOnceTheyLiveAgain() {
        go("test:moon");
        ana.dead = true;
        close("test:moon");
        second();
        assertThat(hands.moves).isEqualTo(1);

        ana.dead = false;
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void joiningAfterThePlaceWentAwayLeadsToThePointBeforeItIsErased() {
        logOutOnTheMoon();

        join("main");
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(store.saved).containsEntry(player, HOME);

        second();
        assertThat(store.saved).isEmpty();
    }

    @Test
    void joiningUsesTheNextWayWhenThePointsWorldIsGoneToo() {
        logOutOnTheMoon();
        hands.nearWorks = false;
        hands.entrances.remove("default");

        join("another");

        assertThat(ana.head).isEqualTo(MAIN);
    }

    @Test
    void joiningInAnOpenPlaceOrWithoutAPointChangesNothing() {
        assertThat(hands.rule.instead(player, "main")).isCompletedWithValue(Optional.empty());

        logOutOnTheMoon();
        assertThat(hands.rule.instead(player, "test_moon")).isCompletedWithValue(Optional.empty());
    }

    @Test
    void aJoinThatCannotLeadBackGoesOnAndKeepsThePointForTheNext() {
        logOutOnTheMoon();
        hands.nearWorks = false;
        hands.broken = true;
        hands.mainWorks = false;

        join("main");
        second();
        second();
        assertThat(ana.head).isEqualTo(MAIN);
        assertThat(store.saved).containsEntry(player, HOME);

        logOut();
        hands.nearWorks = true;
        join("main");
        assertThat(ana.head).isEqualTo(HOME);
        second();
        assertThat(store.saved).isEmpty();
    }

    @Test
    void aJoinDoesNotWaitForever() {
        logOutOnTheMoon();
        hands.searching = new CompletableFuture<>();
        var joining = hands.rule.instead(player, "main");
        assertThat(joining).isNotDone();
        assertThat(scheduler.entries.getLast().delay).hasSeconds(10);

        scheduler.runAll();

        assertThat(joining).isCompletedWithValue(Optional.empty());
        ana.head = MAIN;
        second();
        assertThat(store.saved).containsEntry(player, HOME);
    }

    private boolean teleport(String from, String to) {
        return teleports.mayTravel(player, player, from, to);
    }

    @Test
    void aTeleportRequestNeedsThePermissionOfThePlaceAsItIsNow() {
        assertThat(teleport("test_moon", "test_moon")).isTrue();
        assertThat(teleport("test_space", "test_space")).isTrue();

        allowed = false;

        assertThat(teleport("test_moon", "test_moon")).isFalse();
    }

    @Test
    void aTeleportRequestNeverEntersAPlaceFromAnotherWorld() {
        assertThat(teleport("default", "test_moon")).isFalse();
        assertThat(teleport("test_space", "test_moon")).isFalse();
    }

    @Test
    void aTeleportRequestToAWorldThatIsNoPlaceIsNeverOurBusiness() {
        allowed = false;

        assertThat(teleport("default", "default")).isTrue();
        assertThat(teleport("test_moon", "default")).isTrue();
    }

    @Test
    void noTeleportRequestInAClosedPlace() {
        close("test:moon");

        assertThat(teleport("test_moon", "test_moon")).isFalse();
    }

    @Test
    void noTeleportRequestWhileATripIsUnderWay() {
        opening = new CompletableFuture<>();
        go("test:space");

        assertThat(teleport("test_moon", "test_moon")).isFalse();
    }

    @Test
    void aTeleportRequestDoesNotRescueTheStranded() {
        go("test:space");
        nextMinute();
        tick.take(new FakeFloatingBody(player), 1 / 30.0);
        for (int i = 0; i < 10; i++) {
            second();
        }

        assertThat(teleport("test_space", "test_space")).isFalse();
        assertThat(store.saved).containsEntry(player, HOME);
    }

    @Test
    void whoCanMoveByAnotherModIsNotStrandedSoTheirTeleportRequestIsNotRefusedForIt() {
        movesOtherwise = true;
        go("test:space");
        nextMinute();
        tick.take(new FakeFloatingBody(player), 1 / 30.0);
        for (int i = 0; i < 12; i++) {
            second();
        }

        assertThat(teleport("test_space", "test_space")).isTrue();
    }

    @Test
    void theTeleportGuardGoesWithTheMod() {
        assertThat(guarding).isTrue();

        travel.shutdown();

        assertThat(guarding).isFalse();
    }

    @Test
    void ourOpenSpaceIsEnteredWhereItsAreasSayAndAnotherModsBySheet() {
        sheets = List.of(place("test:moon", false), withMoon(place("multiversaltale:open_space", true)));
        places.reload();
        areas.build(Optional.empty());

        go("multiversaltale:open_space");

        // From the main world, which the fake layout puts beside the Moon at its arrival distance.
        assertThat(ana.head.x()).isEqualTo(640 + "multiversaltale:moon".length());
    }

    private static PlaceSheet withMoon(PlaceSheet sheet) {
        return new PlaceSheet(
                sheet.id(),
                sheet.name(),
                sheet.terrain(),
                sheet.weather(),
                sheet.gravity(),
                sheet.pressure(),
                sheet.air(),
                sheet.temperatureMin(),
                sheet.temperatureMax(),
                sheet.sunlight(),
                sheet.dayLength(),
                sheet.radiation(),
                sheet.floating(),
                List.of(new Body("multiversaltale:moon", Vec.ZERO, 64)));
    }

    private static SpaceLayout layout(String world) {
        return new SpaceLayout() {
            @Override
            public boolean free(double x, double z, double radius) {
                return true;
            }

            @Override
            public Optional<Block> block(String area, Vec local) {
                return Optional.of(new Block(world, local.plus(new Vec(area.length(), 0, 0))));
            }

            @Override
            public Optional<Local> local(Block block) {
                return Optional.empty();
            }

            @Override
            public double room(String area) {
                return 100_000;
            }
        };
    }

    private void close(String place) {
        sheets = sheets.stream().filter(sheet -> !sheet.id().equals(place)).toList();
        places.reload();
    }

    private void logOutOnTheMoon() {
        go("test:moon");
        second();
        logOut();
    }

    private void logOut() {
        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
    }

    /** As Hytale does: it picks a world, asks, and only then puts the player in one. */
    private void join(String picked) {
        ana.head = hands.rule.instead(player, picked).join().orElse(new Spot(picked, 0, 70, 0));
    }

    /** Hytale's own respawn leaves the player in the world they died in. */
    private void dieAndRespawn() {
        ana.dead = true;
        second();
        ana.dead = false;
        revived.accept(player);
    }

    private void wakeAtBed() {
        wake(BED, true);
    }

    /** The engine changes the transform, then removes DeathComponent and synchronously calls the listener. */
    private void wake(Spot target, boolean ownBed) {
        ana.dead = true;
        second();
        engineRespawn(target, ownBed);
    }

    private void engineRespawn(Spot target, boolean ownBed) {
        ana.head = target;
        ana.dead = false;
        bedLanding = ownBed ? target : null;
        try {
            revived.accept(player);
        } finally {
            bedLanding = null;
        }
    }

    private void fillBedRoom() {
        rooms.load(BED.world(), MAKER, SavedRoom.NEW, false);
        roomSeconds(12);
    }

    private void roomSeconds(int seconds) {
        for (int tick = 0; tick < seconds * 20; tick++) {
            clock.now = clock.now.plusMillis(50);
            rooms.tick(BED.world(), bedBlocks);
        }
    }

    @Test
    void anOwnBedInAFullRoomKeepsThePlayerThere() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        second();
        second();
        assertThat(ana.head).isEqualTo(BED);
    }

    @Test
    void stayingAtABedKeepsTheOrdinaryWayHome() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(BED);
        assertThat(travel.back(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void walkingBeforeTheFirstTurnDoesNotChangeTheBedAnswer() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        Spot walked = new Spot(BED.world(), 0.8, 100.5, 0.8);
        ana.head = walked;
        second();
        assertThat(ana.head).isEqualTo(walked);
    }

    @Test
    void aLaterTeleportToTheBedDoesNotChangeTheSpawnAnswer() {
        go("test:moon").join();
        fillBedRoom();
        wake(MOON, false);
        ana.head = BED;
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void dyingBesideABlockedBedDoesNotMakeAWorldSpawnABedLanding() {
        go("test:moon").join();
        fillBedRoom();
        ana.head = new Spot(BED.world(), 1.5, 100.5, 0.5);
        wake(new Spot(BED.world(), 54, 100, 0), false);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void anOpenRoomDoesNotKeepABedAfterGraceEnds() {
        go("test:moon").join();
        bedBlocks.open(true);
        fillBedRoom();
        wakeAtBed();
        clock.now = clock.now.plusSeconds(10);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aLeakingRoomDoesNotKeepABed() {
        go("test:moon").join();
        fillBedRoom();
        bedBlocks.open(true);
        roomSeconds(2);
        assertThat(rooms.ending(BED)).isPresent();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void switchedOffAirDoesNotKeepABed() {
        go("test:moon").join();
        fillBedRoom();
        rooms.switchTo(BED.world(), MAKER, false);
        assertThat(rooms.ending(BED)).isPresent();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aChangedRoomCannotBeConfirmedFromItsOldFullCache() {
        go("test:moon").join();
        fillBedRoom();
        bedBlocks.open(true);
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(BED);
        roomSeconds(2);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void anUnloadedMachineCannotBeConfirmedFromItsOldFullCache() {
        go("test:moon").join();
        fillBedRoom();
        rooms.unload(BED.world(), MAKER);
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(BED);
        clock.now = clock.now.plusSeconds(10);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aSavedRoomCanBeConfirmedAfterTheRespawnTurn() {
        go("test:moon").join();
        rooms.load(BED.world(), MAKER, new SavedRoom(true, true, Optional.empty()), false);
        wakeAtBed();
        clock.now = clock.now.plusSeconds(12);
        second();
        assertThat(ana.head).isEqualTo(BED);
        roomSeconds(2);
        second();
        clock.now = clock.now.plusSeconds(30);
        second();
        assertThat(ana.head).isEqualTo(BED);
    }

    @Test
    void anUnsearchedRoomCannotKeepThePlayerAtTheThirtySecondEdge() {
        go("test:moon").join();
        rooms.load(BED.world(), MAKER, new SavedRoom(true, true, Optional.empty()), false);
        wakeAtBed();
        clock.now = clock.now.plusSeconds(30).minusMillis(1);
        second();
        assertThat(ana.head).isEqualTo(BED);
        clock.now = clock.now.plusMillis(1);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aMachineThatLoadsAfterTheBedGetsItsChanceToFillTheRoom() {
        go("test:moon").join();
        wakeAtBed();
        clock.now = clock.now.plusSeconds(2);
        second();
        assertThat(ana.head).isEqualTo(BED);
        rooms.load(BED.world(), MAKER, new SavedRoom(true, true, Optional.empty()), false);
        roomSeconds(2);
        second();
        clock.now = clock.now.plusSeconds(10);
        second();
        assertThat(ana.head).isEqualTo(BED);
    }

    @Test
    void absentMachineGraceEndsAtTenSeconds() {
        go("test:moon").join();
        wakeAtBed();
        clock.now = clock.now.plusSeconds(10).minusMillis(1);
        second();
        assertThat(ana.head).isEqualTo(BED);
        clock.now = clock.now.plusMillis(1);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void disconnectDuringTheWaitKeepsTheWayHomeDue() {
        go("test:moon").join();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(BED);
        logOut();
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void restartingDuringTheWaitKeepsTheWayHomeDue() {
        go("test:moon").join();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(BED);
        assertThat(keep.read(player, "respawned")).isNotEmpty();
        travel.saveKept();
        travel.shutdown();
        turns.clear();
        start();
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void wokeInFullRoomThenWalksOutIsNotSentHomeByRespawnRule() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        second(); // FULL confirmed: returnDue=false, way home kept
        assertThat(ana.head).isEqualTo(BED);
        clock.now = clock.now.plusSeconds(31);
        ana.head = new Spot(BED.world(), 51, 100, 0); // walked out of the room, still in the moon
        second();
        assertThat(ana.head).isEqualTo(new Spot(BED.world(), 51, 100, 0)); // not sent home by the respawn rule
    }

    @Test
    void wokeInFullRoomThenRoomOpensNoRespawnTripHome() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        second(); // FULL confirmed: returnDue=false
        assertThat(ana.head).isEqualTo(BED);
        bedBlocks.open(true); // the sealed room opens / leaks
        clock.now = clock.now.plusSeconds(31);
        second(); // returnDue=false: ordinary air rules handle it, no respawn trip home
        assertThat(ana.head).isEqualTo(BED); // still at the bed
    }

    @Test
    void wokeInFullRoomThenRestartStillAtBedNotSentHome() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        second(); // FULL confirmed: returnDue=false, way home kept
        assertThat(ana.head).isEqualTo(BED);
        assertThat(keep.read(player, "respawned")).isEmpty(); // settled, not due
        travel.saveKept();
        travel.shutdown();
        turns.clear();
        start(); // ana is back at HOME; simulate the player being in the no-air moon
        ana.head = MOON;
        second(); // returnDue=false was persisted: not sent home by the respawn rule
        assertThat(ana.head).isEqualTo(MOON); // still in the moon, not sent home
    }

    @Test
    void aSecondDeathDoesNotInheritThePreviousBedAnswer() {
        go("test:moon").join();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(BED);
        engineRespawn(MOON, false);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aPlaceRemovedDuringTheWaitSendsThePlayerHome() {
        go("test:moon").join();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(BED);
        sheets = List.of();
        places.reload();
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void bedReadFailureSendsThePlayerHome() {
        go("test:moon").join();
        bedReadThrows = true;
        fillBedRoom();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(travelLog.lines.stream().filter(line -> line.contains("Could not read a player's respawn bed")))
                .hasSize(1);
    }

    @Test
    void aRoomReadFailureSendsThePlayerHomeAndIsLogged() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        bedBlocks.failRead = true;
        second();
        second();
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(travelLog.lines.stream().filter(line -> line.contains("Could not read the air at a respawn bed")))
                .hasSize(1);
    }

    @Test
    void missingAirWhileWaitingDoesNotDrainAirOrExposeThePlayerToPressureDamage() {
        go("test:moon").join();
        var exposure = new PlaceExposure(places, air);
        var airModule = new AirModule(air, lungs);
        airModule.setup(context);
        airModule.start(context);
        settings.speed(Danger.AIR, 10);
        settings.speed(Danger.PRESSURE, 10);
        var worldDangers = new ArrayList<Consumer<LivingBody>>();
        var dangerModule =
                new DangerModule(exposure, worldDangers::add, new Dangers(travelLog), NoZones.make(), events);
        dangerModule.setup(new ModuleContext(context.capabilities(), null, events, scheduler, travelLog));
        dangerModule.start(context);
        assertThat(air.around(player, MOON).air()).isEqualTo(Air.UNKNOWN);
        for (int i = 0; i < 11; i++) {
            clock.now = clock.now.plusSeconds(1);
            air.around(player, MOON);
        }
        assertThat(exposure.needsGas(player, MOON, settings)).isTrue();
        assertThat(exposure.of(ana).strengths()).containsEntry(Danger.PRESSURE, 1.0);
        lungs.tick();
        assertThat(lungs.oxygen).isEqualTo(9);

        wakeAtBed();
        // The next engine breathing tick may come before the mod's once-per-second turns.
        lungs.tick();
        second();
        for (int i = 0; i < 3; i++) {
            worldDangers.forEach(turn -> turn.accept(ana));
        }

        assertThat(lungs.oxygen).isEqualTo(9);
        assertThat(exposure.needsGas(player, BED, settings)).isFalse();
        assertThat(exposure.of(ana).strength(Danger.PRESSURE)).isZero();
        assertThat(ana.harm).isEmpty();
    }

    /** Hytale reuses the breathing answer when the block and fluid have not changed. */
    private final class BreathingCache implements Breathing {
        private Predicate<Breather> noAir;
        private Boolean suffocating;
        private int oxygen = 10;

        @Override
        public void stopWhere(Predicate<Breather> check) {
            noAir = check;
        }

        @Override
        public void askAgain() {
            suffocating = null;
        }

        void tick() {
            if (suffocating == null) {
                suffocating = noAir.test(new Breather(player, ana.head, Suit.NONE));
            }
            if (suffocating) {
                oxygen--;
            }
        }
    }

    @Test
    void walkingOutDuringTheWaitUsesTheCurrentHeadForAir() {
        go("test:moon").join();
        wakeAtBed();
        second();
        assertThat(ana.head).isEqualTo(BED);
        fillBedRoom();
        ana.head = new Spot(BED.world(), 51, 100, 0);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void leavingTheWorldEndsTheBedWait() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        assertThat(ana.head).isEqualTo(BED);
        hands.moving = CompletableFuture.failedFuture(new IllegalStateException("home is loading"));
        ana.head = new Spot("test_space", 30, 100, 0);
        second();
        hands.moving = CompletableFuture.completedFuture(null);
        clock.now = clock.now.plusSeconds(11);
        ana.head = BED;
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aTripOutAndBackBetweenTurnsStillEndsTheWait() {
        go("test:moon").join();
        fillBedRoom();
        wakeAtBed();
        // Cross-world teleports remove the old player entity from its store.
        leftWorld.accept(player);
        ana.head = new Spot("test_space", 30, 100, 0);
        leftWorld.accept(player);
        ana.head = BED;
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aBedCannotPreventBeingSentHomeFromAnOwnLandRealm(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        ownLand(folder);
        go("test:land").join();
        wake(new Spot("test_land", 0, 100, 0), true);
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void losingStationMembershipDuringTheWaitSendsThePlayerHome() {
        PlaceSheet openSpace = place(Stations.OPEN_SPACE, true);
        go("test:moon").join();
        sheets = List.of(place("test:moon", false), openSpace);
        places.reload();
        Spot stationBed = new Spot(openSpace.worldName(), 1024.5, 120.5, 0.5);
        var station = new Station(
                "test", 0, "Station", PlayerId.of(UUID.randomUUID()), Set.of(player), Station.State.OPEN, "claim", "");
        stationStore.save(station);
        ana.head = stationBed;
        wake(stationBed, true);
        second();
        assertThat(ana.head).isEqualTo(stationBed);
        stationStore.save(station.without(player));
        second();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void ghostsAreNotMovedByTheBedOrHomeRule() {
        settings.ghosts = true;
        go("test:moon").join();
        wakeAtBed();
        assertThat(dies.test(new GhostBodies.Death(player, BED, false, null))).isTrue();
        clock.now = clock.now.plusSeconds(31);
        second();
        assertThat(ana.head).isEqualTo(BED);
    }

    @Test
    void aMatchedRealmTripTakesPriorityOverAFullRoom(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        go("test:moon").join();
        fillBedRoom();
        answer = CompletableFuture.completedFuture(Optional.empty());
        assertThat(dies.test(new GhostBodies.Death(player, MOON, false, null))).isFalse();
        wakeAtBed();
        second();
        assertThat(ana.head.world()).isEqualTo("test_land");
    }

    @Test
    void aRefusedRealmTripStillLetsThePlayerStayAtTheBed(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        go("test:moon").join();
        fillBedRoom();
        assertThat(dies.test(new GhostBodies.Death(player, MOON, false, null))).isFalse();
        events.subscribe(RealmEntering.class, RealmEntering::cancel);
        wakeAtBed();
        second();
        assertThat(ghosts.deathRealm(player)).isEmpty();
        second();
        assertThat(ana.head).isEqualTo(BED);
    }

    @Test
    void aFailedRealmTripStillLetsThePlayerStayAtTheBed(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        go("test:moon").join();
        fillBedRoom();
        opening = CompletableFuture.failedFuture(new IllegalStateException("world could not open"));
        answer = CompletableFuture.completedFuture(Optional.empty());
        assertThat(dies.test(new GhostBodies.Death(player, MOON, false, null))).isFalse();
        wakeAtBed();
        second();
        assertThat(ghosts.deathRealm(player)).isEmpty();
        second();
        assertThat(ana.head).isEqualTo(BED);
    }

    @Test
    void whoDiesWhereThereIsNoAirComesBackWhereTheyLeftFrom() {
        go("test:moon").join();
        fighting = true;

        dieAndRespawn();
        second();

        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aRespawnBetweenTwoTurnsSendsThemHomeToo() {
        go("test:moon").join();

        revived.accept(player);
        second();

        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aWayHomeThatFailsAfterARespawnIsTriedAgain() {
        go("test:moon").join();
        hands.moving = CompletableFuture.failedFuture(new IllegalStateException("no"));
        dieAndRespawn();
        second();
        assertThat(ana.head).isEqualTo(MOON);

        hands.moving = CompletableFuture.completedFuture(null);
        logOut();
        clock.now = clock.now.plusSeconds(11);
        second();

        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void someoneDeadAgainIsNotMoved() {
        go("test:moon").join();
        ana.dead = true;

        revived.accept(player);
        second();

        assertThat(ana.head).isEqualTo(MOON);
    }

    @Test
    void aRespawnWhereThereIsAirChangesNothing() {
        PlaceSheet bare = place("test:moon", false);
        sheets = List.of(new PlaceSheet(
                bare.id(),
                bare.name(),
                bare.terrain(),
                bare.weather(),
                bare.gravity(),
                new Fact.Known<>(101_325.0, "test", Optional.empty(), true),
                new Fact.Known<>(Map.of("O2", 0.21), "test", Optional.empty(), true),
                bare.temperatureMin(),
                bare.temperatureMax(),
                bare.dayLength(),
                bare.sunlight(),
                bare.radiation(),
                false,
                List.of()));
        places.reload();
        go("test:moon").join();

        dieAndRespawn();
        second();

        assertThat(ana.head).isEqualTo(MOON);
        revived.accept(PlayerId.of(java.util.UUID.randomUUID()));
    }

    @Test
    void aDeathThatARealmTakesIsNeverAGhostAndMovesThePlayerToTheRealmAfterRespawn(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.isGhost(player)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));

        ana.dead = true;
        second();
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(hands.moves).isZero();
        assertThat(ghosts.deathRealm(player)).contains("test:land");
        ana.dead = false;
        revived.accept(player);
        second();
        waitForDeathRealmCleared();

        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        assertThat(ghosts.deathRealm(player)).isEmpty();
        assertThat(messenger.textsTo(player)).contains("multiversaltale.travel.death_arrived");
        assertThat(travel.leaveRealm(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void theWayHomeIsKeptWhileTheDeathTripStillWaits(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        assertThat(go("test:moon").join()).isEqualTo(TripEnd.ARRIVED);
        second();
        deathInWorldMode.accept(new GhostBodies.Death(player, MOON, false, null));
        ana.head = SPAWN;
        ana.worldDeathMode = true;
        second();
        second();

        ana.worldDeathMode = false;
        answer = CompletableFuture.completedFuture(Optional.empty());
        second();
        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(travel.leaveRealm(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aWorldsDeathModeIsNotAnOrdinaryRespawn(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        var death = new GhostBodies.Death(player, HOME, false, null);
        ana.dead = true;
        deathInWorldMode.accept(death);
        assertThat(ghosts.deathRealm(player)).contains("test:land");

        // Hytale removes DeathComponent (triggering onRevived) before applying its own death mode.
        ana.dead = false;
        revived.accept(player);
        ana.worldDeathMode = true;
        second();
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(ghosts.deathRealm(player)).contains("test:land");
        assertThat(ghosts.isGhost(player)).isFalse();

        ana.worldDeathMode = false;
        second();
        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void withTheSettingOffNoSheetDeathCounts(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = false;
        deathRealm(folder);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isTrue();
        assertThat(ghosts.isGhost(player)).isTrue();
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void quittingOnTheDeathScreenSavesTheTripForTheNextJoin(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        // The remembered death realm is kept, so a trip happens at the next join.
        travel.shutdown();
        turns.clear();
        start();
        deathRealm(folder);
        second();
        waitForDeathRealmCleared();
        waitForHeadAt(new Spot("test_land", 0, 100, 0));
        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void respawnWithoutAirAndAMatchTheRealmReplacesSentHome(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        go("test:moon").join();
        ana.dead = true;
        GhostBodies.Death death = new GhostBodies.Death(player, MOON, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        ana.dead = false;
        revived.accept(player);
        second();
        waitForDeathRealmCleared();
        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void aCancelledPlaceEnteringStopsTheDeathTripAndClearsTheDue(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        events.subscribe(PlaceEntering.class, event -> event.cancel("The gate is sealed"));
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        revived.accept(player);
        second();
        waitForDeathRealmCleared();
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(ghosts.deathRealm(player)).isEmpty();
        assertThat(travel.refusal(player).orElse("")).contains("The gate is sealed");
        assertThat(travel.isTravelling(player)).isFalse();
    }

    @Test
    void aCancelledRealmEnteringStopsDeathTravel(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        events.subscribe(RealmEntering.class, RealmEntering::cancel);
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isFalse();
        revived.accept(player);
        second();

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void aDeathOnOwnLandMatchesNothing(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        wireRealms();
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        // The player is inside the realm: deaths there match nothing, no loop.
        assertThat(go("test:land").join()).isEqualTo(TripEnd.ARRIVED);
        GhostBodies.Death death = new GhostBodies.Death(player, new Spot("test_land", 0, 100, 0), false, null);
        assertThat(dies.test(death)).isTrue();
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void aDeathInsideAHiddenLayerMatchesNothing(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        wireRealms();
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        hiddenLayer();
        assertThat(realms.enter(player, "test:veil")).isEqualTo(Entered.OK);

        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void aRealmTakesEveryDeathEvenWithGhostsOff(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        settings.ghosts = false;
        settings.realmsDead = true;
        allowed = false;
        mayUseClaim = false;
        deathRealm(folder);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, true, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.isGhost(player)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));

        revived.accept(player);
        second();
        waitForDeathRealmCleared();

        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void aRealmWithoutDeathDoesNotMatchEvenWithTheSettingOn(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = true;
        ownLand(folder);

        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isTrue();
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void twoMatchingRealmsAlphabeticalWins(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        sheets = new net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles(
                        Map.of("land.json", """
                                        {"id":"test:land","name":"land","realm":{"playersMayEnter":true,"death":{}},
                                         "world":{"terrain":"Land","weather":"Land_Sky"}}
                                        """, "abbey.json", """
                                        {"id":"test:abbey","name":"abbey","realm":{"playersMayEnter":true,"death":{}},
                                         "world":{"terrain":"Land","weather":"Land_Sky"}}
                                        """), folder, new RecordingLog())
                .load()
                .places();
        places.reload();
        hands.entrances.put("test_land", new Spot("test_land", 0, 100, 0));
        hands.entrances.put("test_abbey", new Spot("test_abbey", 0, 100, 0));
        // Both priority 0 (withoutOwners): test:abbey comes before test:land in the alphabet.
        assertThat(places.deathRealms().stream()
                        .map(net.ofatech.multiversaltale.domain.model.place.PlaceSheet::id)
                        .findFirst())
                .isEqualTo(Optional.of("test:abbey"));
    }

    @Test
    void twoMatchingRealmsTheHigherPriorityWins() {
        settings.ghosts = true;
        settings.realmsDead = true;
        net.ofatech.multiversaltale.domain.model.place.Fact<Double> unknown =
                new net.ofatech.multiversaltale.domain.model.place.Fact.Unknown<>("?");
        net.ofatech.multiversaltale.domain.model.place.Starlight starlight =
                new net.ofatech.multiversaltale.domain.model.place.Starlight(4000, 9000, 18000);
        net.ofatech.multiversaltale.domain.model.place.PlaceSheet landA =
                deathRealmSheet("test:landA", "A", true, unknown, starlight);
        net.ofatech.multiversaltale.domain.model.place.PlaceSheet landB =
                deathRealmSheet("test:landB", "B", true, unknown, starlight);
        net.ofatech.multiversaltale.domain.ports.place.PlaceSource source =
                new net.ofatech.multiversaltale.domain.ports.place.PlaceSource() {
                    @Override
                    public net.ofatech.multiversaltale.domain.model.place.PlaceCatalog load() {
                        return new net.ofatech.multiversaltale.domain.model.place.PlaceCatalog(
                                List.of(landA, landB), List.of(), List.of(), Optional.empty());
                    }

                    @Override
                    public String idOf(String sheet) {
                        return sheet.contains("landA") ? "test:landA" : "test:landB";
                    }
                };
        Places priorityPlaces = Places.withoutOwners(source);
        priorityPlaces.register("modA", Integer.MIN_VALUE, "{\"id\":\"test:landA\"}");
        priorityPlaces.register("modB", 10, "{\"id\":\"test:landB\"}");
        // Higher priority wins, then the id first in the alphabet.
        assertThat(priorityPlaces.deathRealms().stream()
                        .map(net.ofatech.multiversaltale.domain.model.place.PlaceSheet::id)
                        .findFirst())
                .isEqualTo(Optional.of("test:landB"));
        priorityPlaces.register("modC", 5, "{\"id\":\"test:landB\"}");
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> assertThat(priorityPlaces.deathRealms().stream()
                                .map(net.ofatech.multiversaltale.domain.model.place.PlaceSheet::id)
                                .findFirst())
                        .isEqualTo(Optional.of("test:landB"))))
                .isNull();
    }

    @Test
    void dyingAgainWhileWaitingKeepsTheNewDeathsChoice(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        var death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        answer = new CompletableFuture<>();
        revived.accept(player);
        second();
        assertThat(travel.isTravelling(player)).isTrue();

        ana.dead = true;
        assertThat(dies.test(death)).isFalse();
        second();

        assertThat(ghosts.deathRealm(player)).contains("test:land");
        answer.complete(Optional.empty());
        ana.dead = false;
        revived.accept(player);
        second();
        assertThat(ana.head.world()).isEqualTo("test_land");
    }

    @Test
    void settingTurnedOffBetweenDeathAndRespawnTheChoiceStands(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        // The admin switches the setting off before the respawn: the choice made at death stands.
        settings.realmsDead = false;

        revived.accept(player);
        second();
        waitForDeathRealmCleared();

        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void sheetRemovedBetweenDeathAndRespawn(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        // The realm sheet is removed before the respawn: the choice is cleared, the player stays.
        sheets = List.of();
        places.reload();

        revived.accept(player);
        second();

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void aMissingDeathRealmSendsAnAirlessRespawnHomeEvenOnRejoin(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        assertThat(go("test:moon").join()).isEqualTo(TripEnd.ARRIVED);
        assertThat(dies.test(new GhostBodies.Death(player, MOON, false, null))).isFalse();
        logOut();
        close("test:land");
        join("test_moon");
        second();

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void restartHalfwayKeepsTheDeathChoice(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        // Restart: a new module over the same PlayerKeep still remembers the choice.
        answer = new CompletableFuture<>();
        revived.accept(player);
        second();
        assertThat(travel.isTravelling(player)).isTrue();
        travel.shutdown();
        assertThat(ghosts.deathRealm(player)).contains("test:land");
        answer.complete(Optional.empty());
        turns.clear();
        answer = CompletableFuture.completedFuture(Optional.empty());
        start();
        second();
        waitForDeathRealmCleared();
        waitForHeadAt(new Spot("test_land", 0, 100, 0));

        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void disconnectHalfwayKeepsTheDeathChoice(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isFalse();
        CompletableFuture<Void> firstMove = new CompletableFuture<>();
        hands.moving = firstMove;
        revived.accept(player);
        second();
        assertThat(travel.isTravelling(player)).isTrue();
        assertThat(store.saved).containsEntry(player, HOME);

        logOut();
        assertThat(ghosts.deathRealm(player)).contains("test:land");
        firstMove.complete(null);
        assertThat(ana.head).isEqualTo(HOME);
        hands.moving = CompletableFuture.completedFuture(null);
        join("default");
        second();

        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void quitOnTheDeathScreenThenJoin(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        // The player leaves on the death screen and joins again: the trip happens at the next join.
        events.publish(new net.ofatech.multiversaltale.domain.event.PlayerLeft(
                new net.ofatech.multiversaltale.domain.model.PlayerInfo(player, "Ana")));
        second();
        waitForDeathRealmCleared();
        waitForHeadAt(new Spot("test_land", 0, 100, 0));

        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void aSecondDeathThatMatchesNothingClearsTheOldChoice(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        GhostBodies.Death first = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(first)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        // A second death that no sheet matches clears the remembered choice.
        GhostBodies.Death secondDeath = new GhostBodies.Death(player, HOME, false, null);
        settings.realmsDead = false;
        assertThat(dies.test(secondDeath)).isTrue();
        assertThat(ghosts.deathRealm(player)).isEmpty();

        revived.accept(player);
        second();

        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void theWayHomeIsNotOverwrittenByADeadlyTrip(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        // Leave home for the moon first: the way home is saved (test:moon must still be a place).
        go("test:moon").join();
        nextMinute();
        assertThat(store.saved).containsEntry(player, HOME);
        // Add the death realm alongside the Moon.
        deathRealm(folder);
        // Die on the moon: the realm trip replaces the sent-home move, but the way home stays.
        ana.dead = true;
        GhostBodies.Death death = new GhostBodies.Death(player, MOON, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        ana.dead = false;
        revived.accept(player);
        second();
        waitForDeathRealmCleared();
        waitForHeadAt(new Spot("test_land", 0, 100, 0));

        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        // /realm leave takes the player home, not back to the moon.
        assertThat(travel.leaveRealm(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aRealmTripThatFailsKeepsTheWayHomeAndClearsTheChoice(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        settings.realmsDead = true;
        deathRealm(folder);
        assertThat(go("test:moon").join()).isEqualTo(TripEnd.ARRIVED);
        hands.beforeMove = () -> assertThat(store.saved).containsEntry(player, HOME);
        opening = CompletableFuture.failedFuture(new IllegalStateException("world could not open"));
        answer = CompletableFuture.completedFuture(Optional.empty());
        assertThat(dies.test(new GhostBodies.Death(player, MOON, false, null))).isFalse();
        revived.accept(player);
        second();

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(store.saved).containsEntry(player, HOME);
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void aDeathTripKeepsAnExistingPointEvenAfterRespawningInAnOrdinaryWorld(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        assertThat(go("test:moon").join()).isEqualTo(TripEnd.ARRIVED);
        assertThat(dies.test(new GhostBodies.Death(player, MOON, false, null))).isFalse();
        ana.head = SPAWN;
        revived.accept(player);
        answer = CompletableFuture.completedFuture(Optional.empty());
        second();

        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(travel.leaveRealm(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aFailedMoveFromAnOrdinaryRespawnDoesNotEraseTheSavedReturnPoint(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealm(folder);
        assertThat(go("test:moon").join()).isEqualTo(TripEnd.ARRIVED);
        assertThat(dies.test(new GhostBodies.Death(player, MOON, false, null))).isFalse();
        ana.head = SPAWN;
        revived.accept(player);
        hands.moving = CompletableFuture.failedFuture(new IllegalStateException("could not move"));
        second();
        second();

        assertThat(ana.head).isEqualTo(SPAWN);
        assertThat(ghosts.deathRealm(player)).isEmpty();
        assertThat(store.saved).containsEntry(player, HOME);
    }

    @Test
    void otherModsWatchEnterAndLeaveARealmThroughTheApi(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        wireRealms();
        deathRealm(folder);
        hiddenLayer();

        assertThat(realmsApi.watch(player, "test:veil")).isEqualTo(Entered.OK);
        assertThat(realmsApi.watching(player)).contains("test:veil");
        assertThat(realmsApi.unwatch(player)).isTrue();
        assertThat(realms.watching(player)).isEmpty();

        assertThat(realmsApi.enter(player, "test:veil")).isEqualTo(Entered.OK);
        assertThat(realmsApi.of(player)).contains("test:veil");
        assertThat(realmsApi.leave(player)).isTrue();
        assertThat(realms.of(player)).isEmpty();
    }

    @Test
    void aWatcherDies(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        wireRealms();
        settings.ghosts = true;
        settings.realmsDead = true;
        deathRealm(folder);
        hiddenLayer();
        assertThat(realms.watch(player, "test:veil")).isEqualTo(Entered.OK);
        assertThat(realms.watching(player)).contains("test:veil");
        assertThat(realms.of(player)).isEmpty();
        // A watcher stands outside the layer, so their death matches and the involuntary trip can go ahead.
        assertThat(dies.test(new GhostBodies.Death(player, HOME, false, null))).isFalse();
        answer = CompletableFuture.completedFuture(Optional.empty());
        revived.accept(player);
        second();
        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(ghosts.deathRealm(player)).isEmpty();
        assertThat(realms.watching(player)).isEmpty();
    }

    /** Sets up a fake HelixCoreOffers that returns the given standing value. */
    private void withHelixCore(Double standingValue, boolean standingThrows) {
        this.standingValue = standingValue;
        this.standingThrows = standingThrows;
        this.standingCallCount = 0;
        this.helixCoreCanAnswer = true;
        this.registeredStandings = Set.of("test:karma");
    }

    /** Removes the fake HelixCore so HelixCore can't answer (simulates no HelixCore/too old). */
    private void withoutHelixCore() {
        this.standingValue = null;
        this.standingThrows = false;
        this.standingCallCount = 0;
        this.helixCoreCanAnswer = false;
        this.registeredStandings = Set.of();
    }

    /** Loads a death realm with the given standing limit and re-reads the places. */
    private void deathRealmWithStanding(java.nio.file.Path folder, String standing, Double atMost, Double atLeast) {
        String deathJson = "\"standing\":\"" + standing + "\"";
        if (atMost != null) {
            deathJson += ",\"atMost\":" + atMost;
        }
        if (atLeast != null) {
            deathJson += ",\"atLeast\":" + atLeast;
        }
        String json = "{\"id\":\"test:land\",\"name\":\"land\",\"realm\":{\"death\":{" + deathJson
                + "}},\"world\":{\"terrain\":\"Land\",\"weather\":\"Land_Sky\"}}";
        var catalog = new net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles(
                        Map.of("land.json", json), folder, new RecordingLog())
                .load();
        sheets = Stream.concat(sheets.stream().filter(p -> !p.id().equals("test:land")), catalog.places().stream())
                .toList();
        places.reload();
        hands.entrances.put("test_land", new Spot("test_land", 0, 100, 0));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "-50|-50|false",
                "-51|-50|false",
                "-49|-50|true",
                "0|-50|true",
            })
    void standingAtMostBoundary(
            double standing,
            double atMost,
            boolean expectedDies,
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = true;
        withHelixCore(standing, false);
        deathRealmWithStanding(folder, "test:karma", atMost, null);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isEqualTo(expectedDies);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "50|50|false",
                "49|50|true",
                "51|50|false",
            })
    void standingAtLeastBoundary(
            double standing,
            double atLeast,
            boolean expectedDies,
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = true;
        withHelixCore(standing, false);
        deathRealmWithStanding(folder, "test:karma", null, atLeast);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isEqualTo(expectedDies);
    }

    @Test
    void nanStandingGivesNoMatch(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = true;
        withHelixCore(Double.NaN, false);
        deathRealmWithStanding(folder, "test:karma", -50.0, null);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isTrue();
        assertThat(ghosts.isGhost(player)).isTrue();
    }

    @Test
    void noHelixCoreGivesNoMatch(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = true;
        helixCoreOffers = null;
        start();
        deathRealmWithStanding(folder, "test:karma", -50.0, null);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isTrue();
        assertThat(ghosts.isGhost(player)).isTrue();
    }

    @Test
    void higherPriorityLimitThatFailsFallsThroughToDeathEmpty(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = true;
        withHelixCore(0.0, false);
        String jsonA =
                "{\"id\":\"test:land_a\",\"name\":\"land_a\",\"realm\":{\"death\":{\"standing\":\"test:karma\",\"atMost\":-50}},\"world\":{\"terrain\":\"Land\",\"weather\":\"Land_Sky\"}}";
        String jsonB =
                "{\"id\":\"test:land_b\",\"name\":\"land_b\",\"realm\":{\"death\":{}},\"world\":{\"terrain\":\"Land\",\"weather\":\"Land_Sky\"}}";
        var catalog = new net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles(
                        Map.of("land_a.json", jsonA, "land_b.json", jsonB), folder, new RecordingLog())
                .load();
        assertThat(catalog.problems()).isEmpty();
        sheets = Stream.concat(sheets.stream().filter(p -> !p.id().startsWith("test:land")), catalog.places().stream())
                .toList();
        places.reload();
        hands.entrances.put("test_land_a", new Spot("test_land_a", 0, 100, 0));
        hands.entrances.put("test_land_b", new Spot("test_land_b", 0, 100, 0));
        // Both priority 0: test:land_a sorts before test:land_b alphabetically.
        // test:land_a has atMost -50, standing 0 doesn't match, falls through to test:land_b with death:{}.
        assertThat(places.deathRealms().stream()
                        .map(net.ofatech.multiversaltale.domain.model.place.PlaceSheet::id)
                        .collect(java.util.stream.Collectors.toList()))
                .containsExactly("test:land_a", "test:land_b");
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land_b"));
    }

    @Test
    void standingChangeBetweenDeathAndRespawnKeepsDeathTimeRealm(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        settings.ghosts = true;
        settings.realmsDead = true;
        withHelixCore(-50.0, false);
        deathRealmWithStanding(folder, "test:karma", -50.0, null);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isFalse();
        assertThat(ghosts.deathRealm(player)).isEqualTo(Optional.of("test:land"));

        // Standing changes after death, before respawn.
        ana.dead = true;
        second();
        standingValue = 0.0;
        ana.dead = false;
        revived.accept(player);
        second();
        waitForDeathRealmCleared();

        assertThat(ana.head).isEqualTo(new Spot("test_land", 0, 100, 0));
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void standingIsAskedAtJoin(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = true;
        withHelixCore(-50.0, false);
        deathRealmWithStanding(folder, "test:karma", -50.0, null);
        int before = standingCallCount;
        // A join asks HelixCore once per death-standing id.
        atJoinCallback.test(player);
        assertThat(standingCallCount).isEqualTo(before + 1);
    }

    @Test
    void adminSettingOffMeansNoStandingMatch(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.ghosts = true;
        settings.realmsDead = false;
        withHelixCore(-50.0, false);
        deathRealmWithStanding(folder, "test:karma", -50.0, null);
        GhostBodies.Death death = new GhostBodies.Death(player, HOME, false, null);
        assertThat(dies.test(death)).isTrue();
        assertThat(ghosts.isGhost(player)).isTrue();
        assertThat(ghosts.deathRealm(player)).isEmpty();
    }

    @Test
    void placesProblems_noHelixCore_noStandingProblem(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        deathRealmWithStanding(folder, "test:karma", -50.0, null);
        // helixCoreOffers is null (default): HelixCore can't answer, no error, no problem.
        assertThat(places.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .noneMatch(reason -> reason.startsWith("standing "));
    }

    @Test
    void placesProblems_standingRegistered_noProblem(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        withHelixCore(-50.0, false);
        registeredStandings = Set.of("test:karma");
        places.setHelixCore(helixCoreOffers);
        deathRealmWithStanding(folder, "test:karma", -50.0, null);
        // Standing is registered: no problem.
        assertThat(places.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .noneMatch(reason -> reason.startsWith("standing "));
    }

    @Test
    void placesProblems_neverRegistered_listedOnce(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        withHelixCore(-50.0, false);
        registeredStandings = Set.of();
        places.setHelixCore(helixCoreOffers);
        deathRealmWithStanding(folder, "test:karma", -50.0, null);

        // First call lists the problem.
        assertThat(places.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactly("standing test:karma is not registered with HelixCore");

        // Second call doesn't duplicate.
        assertThat(places.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactly("standing test:karma is not registered with HelixCore");

        // Reload still lists it once.
        places.reload();
        assertThat(places.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactly("standing test:karma is not registered with HelixCore");
    }

    @Test
    void placesProblems_twoRealmsNamingOneMissingStandingAreBothListed(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        withHelixCore(-50.0, false);
        registeredStandings = Set.of();
        places.setHelixCore(helixCoreOffers);
        String sheet = "{\"id\":\"test:%s\",\"name\":\"%s\",\"realm\":{\"death\":{\"standing\":\"test:karma\","
                + "\"atMost\":-50}},\"world\":{\"terrain\":\"Land\",\"weather\":\"Land_Sky\"}}";
        var catalog = new net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles(
                        Map.of(
                                "land_a.json", sheet.formatted("land_a", "land_a"),
                                "land_b.json", sheet.formatted("land_b", "land_b")),
                        folder,
                        new RecordingLog())
                .load();
        sheets = Stream.concat(sheets.stream(), catalog.places().stream()).toList();
        places.reload();

        assertThat(places.problems())
                .filteredOn(problem -> problem.reason().startsWith("standing "))
                .extracting(PlaceCatalog.Problem::file)
                .containsExactly("test.land_a.json", "test.land_b.json");
    }

    @Test
    void placesProblems_standingRegisteredLater_dropsOut(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
        settings.realmsDead = true;
        withHelixCore(-50.0, false);
        registeredStandings = Set.of();
        places.setHelixCore(helixCoreOffers);
        deathRealmWithStanding(folder, "test:karma", -50.0, null);

        // Not registered yet: problem listed.
        assertThat(places.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactly("standing test:karma is not registered with HelixCore");

        // Standing gets registered later (another mod registered it during startup), no reload needed.
        registeredStandings = Set.of("test:karma");
        // Problem drops out.
        assertThat(places.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .noneMatch(reason -> reason.startsWith("standing "));
    }

    @Test
    void anotherModCanRefuseATripBeforeThePlaceIsOpened() {
        events.subscribe(PlaceEntering.class, event -> event.cancel("The gate is sealed"));

        assertThat(go("test:moon").join()).isEqualTo(TripEnd.REFUSED);

        assertThat(openings).isZero();
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(store.saved).isEmpty();
        assertThat(travel.refusal(player)).contains("The gate is sealed");
        assertThat(travel.isTravelling(player)).isFalse();
    }

    @Test
    void aBrokenListenerStopsNobodyAndAnotherStillSaysNo() {
        events.subscribe(PlaceEntering.class, event -> {
            throw new IllegalStateException("broken");
        });
        assertThat(go("test:moon").join()).isEqualTo(TripEnd.ARRIVED);
        clock.now = clock.now.plusSeconds(6);
        ana.head = HOME;

        events.subscribe(PlaceEntering.class, event -> event.cancel(null));

        assertThat(go("test:moon").join()).isEqualTo(TripEnd.REFUSED);
        assertThat(travel.refusal(player)).contains("");
    }

    @Test
    void aListenerThatHangsCancelsNothing() throws Exception {
        var release = new java.util.concurrent.CountDownLatch(1);
        events.subscribe(PlaceEntering.class, event -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            event.cancel("too late");
        });
        try {
            assertThat(go("test:moon").get(5, java.util.concurrent.TimeUnit.SECONDS))
                    .isEqualTo(TripEnd.ARRIVED);
        } finally {
            release.countDown();
        }
    }

    @Test
    void theWayBackIsNeverAskedAbout() {
        assertThat(go("test:moon").join()).isEqualTo(TripEnd.ARRIVED);
        clock.now = clock.now.plusSeconds(6);
        events.subscribe(PlaceEntering.class, event -> event.cancel("no"));

        assertThat(travel.back(player).join()).isEqualTo(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void anAnswerThatComesAfterThePlayerLeftIsForgotten() {
        answer = new CompletableFuture<>();
        var trip = go("test:moon");
        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));

        answer.complete(Optional.of("Sealed"));

        assertThat(trip).isCompletedWithValue(TripEnd.LEFT);
        assertThat(travel.refusal(player)).isEmpty();
    }

    @Test
    void aPlaceThatWentAwayWhileOtherModsWereAskedIsNotOpened() {
        answer = new CompletableFuture<>();
        var trip = go("test:moon");
        sheets =
                sheets.stream().filter(sheet -> !sheet.id().equals("test:moon")).toList();
        places.reload();

        answer.complete(Optional.empty());

        assertThat(trip).isCompletedWithValue(TripEnd.UNKNOWN_PLACE);
        assertThat(openings).isZero();
        stayedHome();
    }

    @Test
    void aPermissionTakenAwayWhileOtherModsWereAskedStopsTheTrip() {
        answer = new CompletableFuture<>();
        var trip = go("test:moon");
        allowed = false;

        answer.complete(Optional.empty());

        assertThat(trip).isCompletedWithValue(TripEnd.NOT_ALLOWED);
        assertThat(openings).isZero();
        stayedHome();
    }

    @Test
    void aPlaceThatWentAwayWhileItsWorldOpenedTakesNobody() {
        opening = new CompletableFuture<>();
        var trip = go("test:moon");
        sheets =
                sheets.stream().filter(sheet -> !sheet.id().equals("test:moon")).toList();
        places.reload();

        opening.complete(null);

        assertThat(trip).isCompletedWithValue(TripEnd.UNKNOWN_PLACE);
        stayedHome();
    }

    @Test
    void aPermissionTakenAwayWhileTheWorldOpenedStopsTheTrip() {
        opening = new CompletableFuture<>();
        var trip = go("test:moon");
        allowed = false;

        opening.complete(null);

        assertThat(trip).isCompletedWithValue(TripEnd.NOT_ALLOWED);
        stayedHome();
    }

    private CompletableFuture<TripEnd> go(String place) {
        return travel.go(player, place);
    }

    /** The player can travel again, and a turn at home drops the point of the trip that failed. */
    private void stayedHome() {
        second();
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(store.saved).isEmpty();
    }

    private void second() {
        turns.forEach(turn -> turn.accept(ana));
    }

    /** The death trip's place question is answered on a virtual thread; wait until the remembered realm is cleared. */
    private void waitForDeathRealmCleared() throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline
                && !ghosts.deathRealm(player).isEmpty()) {
            Thread.sleep(5);
        }
    }

    /** Wait until the player has been moved to the expected spot (the death-trip move is asynchronous). */
    private void waitForHeadAt(Spot expected) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline && !ana.head.equals(expected)) {
            Thread.sleep(5);
        }
        assertThat(ana.head).isEqualTo(expected);
    }

    @Test
    void aPlaceWithoutASafeSpotIsNotSearchedAgainForTenSeconds() {
        hands.entrances.remove("test_moon");

        for (int i = 0; i < 5; i++) {
            assertThat(go("test:moon")).isCompletedWithValue(TripEnd.NO_SAFE_SPOT);
            clock.now = clock.now.plusSeconds(1);
        }
        assertThat(hands.searches).isEqualTo(1);

        clock.now = clock.now.plusSeconds(5);
        go("test:moon");
        assertThat(hands.searches).isEqualTo(2);

        places.reload();
        go("test:moon");
        assertThat(hands.searches).isEqualTo(3);
    }

    private final net.ofatech.multiversaltale.fakes.FakePlayerKeep keep =
            new net.ofatech.multiversaltale.fakes.FakePlayerKeep();

    @Test
    void aRespawnWhereNothingSaysThereIsNoAirChangesNothing() {
        PlaceSheet bare = place("test:moon", false);
        Fact<Double> unknown = new Fact.Unknown<>("?");
        sheets = List.of(new PlaceSheet(
                bare.id(),
                bare.name(),
                bare.terrain(),
                bare.weather(),
                unknown,
                unknown,
                bare.air(),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                false,
                List.of()));
        places.reload();
        go("test:moon").join();

        dieAndRespawn();
        second();

        assertThat(ana.head).isEqualTo(MOON);
    }

    @Test
    void aRestartBetweenTheRespawnAndTheWayHomeStillSendsThemHome() {
        go("test:moon").join();
        revived.accept(player);
        travel.saveKept();

        travel.shutdown();
        turns.clear();
        start();
        second();

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(keep.kept).isEmpty();
    }

    @Test
    void theyArriveInOpenSpaceTenRadiiFromTheMoon() {
        openSpaceWith(body(5, 64));

        go("test:space").join();

        assertThat(ana.head).isEqualTo(new Spot("test_space", 645, 6, 7));
    }

    @Test
    void theyNeverArriveWhereASecondBodyPulls() {
        openSpaceWith(body(5, 64), body(700, 64));

        go("test:space").join();

        assertThat(ana.head).isEqualTo(new Spot("test_space", -635, 6, 7));
    }

    @Test
    void theyArriveAtTheFirstSideOutsideEveryBody() {
        openSpaceWith(body(5, 64), body(700, 1000));

        TripEnd end = go("test:space").join();

        assertThat(end).isEqualTo(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(new Spot("test_space", -635, 6, 7));
    }

    /** Allowed: strictly outside (distance > radius + 16). Exactly at radius + 16 is rejected, matching
     * DriftModule, which lands a player at exactly radius + LANDS_ABOVE (meet lands when not
     * closest > radius + above). */
    @Test
    void aSpotAtExactlyRadiusPlusLandingDistanceIsNotAccepted() {
        openSpaceWith(body(0, 64), body(720, 64));

        assertThat(Travel.arrival(sheets.getFirst())).isEqualTo(Optional.of(new Spot("test_space", -640, 6, 7)));
    }

    @Test
    void aSpotJustOutsideRadiusPlusLandingDistanceIsAccepted() {
        openSpaceWith(body(0, 64), body(720.001, 64));

        assertThat(Travel.arrival(sheets.getFirst())).isEqualTo(Optional.of(new Spot("test_space", 640, 6, 7)));
    }

    @Test
    void aSpotJustInsideRadiusPlusLandingDistanceIsNotAccepted() {
        openSpaceWith(body(0, 64), body(719.999, 64));

        assertThat(Travel.arrival(sheets.getFirst())).isEqualTo(Optional.of(new Spot("test_space", -640, 6, 7)));
    }

    @Test
    void aClearSpotFromOneBodyThatIsWithinTheOthersLandingDistanceMovesToTheNextSide() {
        openSpaceWith(body(0, 64), body(705, 64));

        assertThat(Travel.arrival(sheets.getFirst())).isEqualTo(Optional.of(new Spot("test_space", -640, 6, 7)));
    }

    @Test
    void noClearSpotReturnsEmptyInsteadOfLoopingForever() {
        openSpaceWith(
                body(0, 64),
                new Body("test:moon", new Vec(696, 6, 7), 64),
                new Body("test:moon", new Vec(-696, 6, 7), 64),
                new Body("test:moon", new Vec(0, 6, 700), 64),
                new Body("test:moon", new Vec(0, 6, -700), 64));

        assertThat(Travel.arrival(sheets.getFirst())).isEmpty();
    }

    @Test
    void noBodiesReturnsEmpty() {
        assertThat(Travel.arrival(place("test:space", true))).isEmpty();
    }

    private static net.ofatech.multiversaltale.domain.model.place.Body body(double x, double radius) {
        return new net.ofatech.multiversaltale.domain.model.place.Body(
                "test:moon", new net.ofatech.multiversaltale.domain.model.place.Vec(x, 6, 7), radius);
    }

    private void openSpaceWith(net.ofatech.multiversaltale.domain.model.place.Body... bodies) {
        PlaceSheet bare = place("test:space", true);
        sheets = List.of(new PlaceSheet(
                bare.id(),
                bare.name(),
                bare.terrain(),
                bare.weather(),
                bare.gravity(),
                bare.pressure(),
                bare.air(),
                bare.temperatureMin(),
                bare.temperatureMax(),
                bare.dayLength(),
                bare.sunlight(),
                bare.radiation(),
                true,
                List.of(bodies)));
        places.reload();
    }

    @Test
    void reachingABodyTakesThemThereAndKeepsTheWayBack() {
        openSpaceWith(
                body(5, 64),
                new net.ofatech.multiversaltale.domain.model.place.Body(
                        "test:moon", new net.ofatech.multiversaltale.domain.model.place.Vec(50_000, 0, 0), 64));
        sheets = List.of(sheets.getFirst(), place("test:moon", false));
        places.reload();
        Spot main = ana.head;
        go("test:space").join();
        nextMinute();

        TripEnd end = travel.land(player, "test:moon").join();

        assertThat(end).isEqualTo(TripEnd.ARRIVED);
        nextMinute();
        travel.back(player).join();
        assertThat(ana.head).isEqualTo(main);
    }

    private void nextMinute() {
        second();
        clock.now = clock.now.plusSeconds(60);
    }

    private static PlaceSheet place(String id, boolean floating) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                id,
                "name",
                "none",
                "weather",
                unknown,
                new Fact.Known<>(0.0, "test", Optional.empty(), true),
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                floating,
                List.of());
    }

    private static net.ofatech.multiversaltale.domain.model.place.PlaceSheet deathRealmSheet(
            String id,
            String name,
            boolean death,
            net.ofatech.multiversaltale.domain.model.place.Fact<Double> unknown,
            net.ofatech.multiversaltale.domain.model.place.Starlight starlight) {
        net.ofatech.multiversaltale.domain.model.place.Fact<Map<String, Double>> airUnknown =
                new net.ofatech.multiversaltale.domain.model.place.Fact.Unknown<>("?");
        return new net.ofatech.multiversaltale.domain.model.place.PlaceSheet(
                id,
                name,
                "none",
                "w",
                unknown,
                unknown,
                airUnknown,
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                false,
                List.of(),
                Map.of(),
                unknown,
                List.of(),
                starlight,
                Optional.of(true),
                Optional.empty(),
                Optional.empty(),
                Optional.of(death),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private final class Hands implements Movers {

        private final Map<String, Spot> entrances =
                new HashMap<>(Map.of("test_moon", MOON, "test_space", SPACE, "default", SPAWN));
        private CompletableFuture<Void> moving = CompletableFuture.completedFuture(null);
        private Runnable beforeMove = () -> {};
        private CompletableFuture<Void> searching = CompletableFuture.completedFuture(null);
        private Rule rule;
        private boolean nearWorks = true;
        private boolean mainWorks = true;
        private boolean broken;
        private int moves;
        private int searches;

        @Override
        public Optional<Spot> feet(PlayerId who) {
            return Optional.of(ana.head);
        }

        @Override
        public CompletableFuture<Optional<Spot>> near(Spot spot) {
            return searching.thenApply(done -> Optional.of(spot).filter(same -> nearWorks));
        }

        @Override
        public CompletableFuture<Optional<Spot>> entrance(String world, boolean ground) {
            assertThat(ground).isEqualTo(!world.equals("test_space"));
            searches++;
            if (broken) {
                throw new IllegalStateException("broken");
            }
            return CompletableFuture.completedFuture(Optional.ofNullable(entrances.get(world)));
        }

        @Override
        public CompletableFuture<Optional<Spot>> mainEntrance() {
            return CompletableFuture.completedFuture(Optional.of(MAIN).filter(same -> mainWorks));
        }

        @Override
        public void whenPlaced(Rule asked) {
            rule = asked;
        }

        @Override
        public CompletableFuture<Void> move(PlayerId who, Spot to) {
            return move(who, to, () -> true);
        }

        @Override
        public CompletableFuture<Void> move(PlayerId who, Spot to, java.util.function.BooleanSupplier stillAllowed) {
            beforeMove.run();
            if (ana.dead) {
                return CompletableFuture.failedFuture(new IllegalStateException("dead"));
            }
            moves++;
            return moving.thenRun(() -> {
                if (!stillAllowed.getAsBoolean()) {
                    throw new IllegalStateException("The move is no longer allowed");
                }
                ana.head = to;
            });
        }
    }

    private static final class Store implements ReturnStore {

        private final Map<PlayerId, Spot> saved = new HashMap<>();
        private boolean works = true;

        @Override
        public Optional<Spot> find(PlayerId who) {
            return Optional.ofNullable(saved.get(who));
        }

        @Override
        public boolean save(PlayerId who, Spot point) {
            if (works) {
                saved.put(who, point);
            }
            return works;
        }

        @Override
        public void erase(PlayerId who) {
            saved.remove(who);
        }
    }
}
