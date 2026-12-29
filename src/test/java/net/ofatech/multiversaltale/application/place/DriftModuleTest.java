package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.place.WorldOpener;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerKeep;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class DriftModuleTest {

    private static final double TICK = 1 / 30.0;

    private final FakeFloatingBody body = new FakeFloatingBody(PlayerId.of(UUID.randomUUID()));
    private final DriftModule module;
    private final Places places;
    private Floating.Turn turn;
    private DriftModule restarted;

    DriftModuleTest() {
        places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space(), moon()), List.of()));
        module = new DriftModule(
                places,
                everyTick -> turn = everyTick,
                open(),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        module.setup(null);
    }

    @Test
    void leavingTheGroundInSpaceKeepsTheSpeed() {
        body.ownSpeed = new Vec(3, 1, 0);

        ticks(90);

        assertThat(body.moving).isEqualTo(new Vec(3, 1, 0));
    }

    @Test
    void anAdminsDragSlowsADrifterByThatShareEachSecond() {
        FakePlaceSettings settings = new FakePlaceSettings();
        settings.driftDrag = 50;
        started(module, settings);
        body.ownSpeed = new Vec(4, 0, 0);

        ticks(30);

        assertThat(body.moving.x()).isCloseTo(2, within(0.05));
    }

    @Test
    void theSavedDriftDragSlowsADrifterThroughTheRealSettings() {
        RealPlaceSettings drag = new RealPlaceSettings();
        drag.stored.put("multiversaltale:drift-drag", 50);
        DriftModule slowed = driftWith(drag.settings);
        body.ownSpeed = new Vec(4, 0, 0);
        ticks(30);

        assertThat(body.moving.x()).isCloseTo(2, within(0.05));

        RealPlaceSettings none = new RealPlaceSettings();
        DriftModule plain = driftWith(none.settings);
        body.ownSpeed = new Vec(4, 0, 0);
        ticks(30);

        assertThat(body.moving.x()).isEqualTo(4);
    }

    @Test
    void theStarsBelowFollowTheViewerUnlessTheyAreSwitchedOff() {
        RealPlaceSettings mine = new RealPlaceSettings();
        DriftModule drift = driftWith(mine.settings);
        drift.crossWith(seeing(new OpenSpace.Seen("a:b", Vec.ZERO, 1, 0)));

        ticks(1);
        assertThat(body.drawn).extracting(OpenSpace.Seen::body).containsExactly("a:b", "multiversaltale:lower_stars");
        // Two blocks of shell for each, and planets are drawn up to 150 blocks away.
        assertThat(2 * body.drawn.getLast().radius()).isGreaterThan(150);

        mine.stored.put(
                "multiversaltale:lower-stars@"
                        + net.ofatech.controlcore.domain.model.PlayerId.of(
                                body.player().value()),
                false);
        ticks(1);
        assertThat(body.drawn).extracting(OpenSpace.Seen::body).containsExactly("a:b");

        // Nothing is drawn outside open space, so neither are the stars.
        drift.crossWith(seeing());
        mine.stored.clear();
        ticks(1);
        assertThat(body.drawn).isEmpty();
    }

    @Test
    void eachPlayersBodyStyleIsTheirOwnAndRoundToStart() {
        RealPlaceSettings mine = new RealPlaceSettings();
        DriftModule drift = driftWith(mine.settings);
        drift.crossWith(seeing(new OpenSpace.Seen("a:b", Vec.ZERO, 1, 0)));
        String key = "multiversaltale:my-body-style@";

        mine.stored.put(key + net.ofatech.controlcore.domain.model.PlayerId.of(java.util.UUID.randomUUID()), "blocky");
        ticks(1);
        assertThat(body.drawnBlocky).isFalse();

        mine.stored.put(
                key
                        + net.ofatech.controlcore.domain.model.PlayerId.of(
                                body.player().value()),
                "blocky");
        ticks(1);
        assertThat(body.drawnBlocky).isTrue();
    }

    private static DriftModule.Areas seeing(OpenSpace.Seen... bodies) {
        return new DriftModule.Areas() {
            @Override
            public java.util.Optional<net.ofatech.multiversaltale.application.place.SpaceAreas.Step> step(
                    PlayerId player, Spot feet, double seconds) {
                return java.util.Optional.empty();
            }

            @Override
            public void forget(PlayerId player) {}

            @Override
            public void stuck(PlayerId player) {}

            @Override
            public List<OpenSpace.Seen> view(Spot feet) {
                return List.of(bodies);
            }
        };
    }

    private DriftModule driftWith(PlaceSettings settings) {
        DriftModule drift = new DriftModule(
                places,
                everyTick -> turn = everyTick,
                open(),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        drift.setup(null);
        started(drift, settings);
        return drift;
    }

    @Test
    void aRestartKeepsTheDriftSpeed() {
        FakePlayerKeep store = new FakePlayerKeep();
        restart(store);
        body.ownSpeed = new Vec(3, 1, 0);
        ticks(1);

        restart(store);
        body.ownSpeed = Vec.ZERO;
        ticks(1);

        assertThat(body.moving).isEqualTo(new Vec(3, 1, 0));
    }

    @Test
    void aTickNeverWritesTheSpeed() {
        FakePlayerKeep store = new FakePlayerKeep();
        restart(store);
        body.ownSpeed = new Vec(3, 1, 0);

        ticks(90);

        assertThat(store.writes).isZero();
        assertThat(store.flushes).isZero();
    }

    @Test
    void aSpeedThatEndedDoesNotComeBackAfterARestart() {
        FakePlayerKeep store = new FakePlayerKeep();
        restart(store);
        body.ownSpeed = new Vec(3, 1, 0);
        ticks(1);
        body.canFloat = false;
        ticks(1);

        restart(store);
        body.canFloat = true;
        body.ownSpeed = Vec.ZERO;
        ticks(1);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    private boolean mayLand = true;

    private CompletableFuture<Void> worldOpening = CompletableFuture.completedFuture(null);
    private int opens;
    private boolean worldLoaded;
    private final List<String> landings = new ArrayList<>();
    private final List<String> closed = new ArrayList<>();
    private CompletableFuture<Boolean> landed = new CompletableFuture<>();

    private void listen(DriftModule drift) {
        drift.landWith(new DriftModule.Landing() {
            @Override
            public CompletableFuture<Boolean> land(PlayerId player, String placeId) {
                landings.add(placeId);
                return landed;
            }

            @Override
            public void closed(PlayerId player, String placeId, boolean allowed) {
                closed.add(placeId + " " + allowed);
            }
        });
    }

    private void at(double x) {
        body.position = new Vec(x, 0, 0);
        ticks(1);
    }

    @Test
    void whatIsSeenIsDrawnEveryTurnAndTakenAwayWhereNothingIs() {
        body.drawn = List.of(new OpenSpace.Seen("a:b", Vec.ZERO, 1, 0));

        turn.take(body, 0.05);

        assertThat(body.drawn).isEmpty();
    }

    @Test
    void reachingTheSurfaceAsksForOneLandingAtATime() {
        listen(module);
        at(9_940);
        ticks(90);

        assertThat(landings).containsExactly("test:moon");
    }

    @Test
    void inOurOpenSpaceTheyLandFromSixteenBlocksAboveTheSurface() {
        listen(module);
        module.crossWith(new DriftModule.Areas() {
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

            @Override
            public Optional<List<Body>> bodies(Spot feet) {
                return Optional.of(List.of(new Body("test:moon", new Vec(0, 0, 0), 64)));
            }
        });
        body.position = new Vec(81, 0, 0);
        ticks(3);
        assertThat(landings).isEmpty();

        body.position = new Vec(79, 0, 0);
        ticks(60);

        assertThat(landings).containsExactly("test:moon");
    }

    @Test
    void aFastPlayerCannotPassThroughBetweenTwoTicks() {
        listen(module);
        body.ownSpeed = new Vec(60_000, 0, 0);
        at(9_000);
        at(11_000);

        assertThat(landings).containsExactly("test:moon");
    }

    @Test
    void beingPutOnTheFarSideIsNoLanding() {
        listen(module);
        at(9_000);
        at(11_000);

        assertThat(landings).isEmpty();
    }

    @Test
    void aRefusedLandingIsNotTriedAgainUntilTheyHaveBeenFarAway() {
        listen(module);
        landed = CompletableFuture.completedFuture(false);
        at(9_940);
        ticks(90);

        assertThat(landings).hasSize(1);
        assertThat(body.moving).isEqualTo(Vec.ZERO);

        at(9_000);
        at(9_940);

        assertThat(landings).hasSize(2);
    }

    @Test
    void landingForgetsTheKeptSpeed() {
        FakePlayerKeep store = new FakePlayerKeep();
        restart(store);
        listen(restarted);
        body.ownSpeed = new Vec(3, 0, 0);
        at(9_940);

        landed.complete(true);
        restart(store);
        body.ownSpeed = Vec.ZERO;
        at(0);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    @Test
    void theWorldStartsOpeningAtTwoRadii() {
        listen(module);
        at(9_800);
        assertThat(opens).isZero();

        at(9_880);
        ticks(30);

        assertThat(opens).isEqualTo(1);
    }

    @Test
    void aWorldNotOpenAtTheSurfaceClosesTheBody() {
        listen(module);
        worldOpening = new CompletableFuture<>();
        at(9_880);
        at(9_940);
        worldOpening.complete(null);
        ticks(90);

        assertThat(landings).isEmpty();
        assertThat(closed).containsExactly("test:moon true");
    }

    @Test
    void aBodyTheyMayNotLandOnIsSaidOnceAndTakesNobodyIn() {
        listen(module);
        mayLand = false;
        at(9_880);
        ticks(90);
        at(9_940);

        assertThat(landings).isEmpty();
        assertThat(closed).containsExactly("test:moon false");
        assertThat(opens).isZero();
    }

    @Test
    void aFrozenPlayerIsHeldAndDriftsOnWhenLetGo() {
        AtomicBoolean frozen = new AtomicBoolean();
        module.heldBy(player -> frozen.get());
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(1);
        body.ownSpeed = Vec.ZERO;

        frozen.set(true);
        ticks(1);
        assertThat(body.moving).isEqualTo(Vec.ZERO);

        frozen.set(false);
        ticks(1);
        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));
    }

    /** Starts the module as the server does, so that it hears who leaves. */
    private DomainEventBus started(DriftModule drift) {
        return started(drift, null);
    }

    private DomainEventBus started(DriftModule drift, PlaceSettings settings) {
        DomainEventBus events = new DomainEventBus(new RecordingLog());
        Capabilities offered = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return capability == PlaceSettings.class
                        ? Optional.ofNullable(settings).map(capability::cast)
                        : Optional.empty();
            }
        };
        drift.start(new ModuleContext(offered, null, events, null, new RecordingLog()));
        return events;
    }

    private void leaves(DomainEventBus events) {
        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
    }

    @Test
    void whoeverLeavesFindsNoBodyClosedWhenTheyComeBack() {
        listen(module);
        DomainEventBus events = started(module);
        landed = CompletableFuture.completedFuture(false);
        at(9_940);
        leaves(events);

        at(9_940);

        assertThat(landings).hasSize(2);
    }

    @Test
    void whoeverLeavesIsToldAgainWhenTheyComeBack() {
        listen(module);
        DomainEventBus events = started(module);
        mayLand = false;
        at(9_880);
        leaves(events);

        at(9_880);

        assertThat(closed).hasSize(2);
    }

    @Test
    void leavingFreesALandingThatWasStillRunning() {
        listen(module);
        DomainEventBus events = started(module);
        at(9_940);
        leaves(events);

        at(9_940);

        assertThat(landings).hasSize(2);
    }

    @Test
    void aLandingThatThrowsLetsThemLandLater() {
        module.landWith(new DriftModule.Landing() {
            @Override
            public CompletableFuture<Boolean> land(PlayerId player, String placeId) {
                landings.add(placeId);
                throw new IllegalStateException("broken");
            }

            @Override
            public void closed(PlayerId player, String placeId, boolean allowed) {}
        });
        at(9_940);
        at(9_000);
        at(9_940);

        assertThat(landings).hasSize(2);
    }

    @Test
    void aLandingThatNeverEndsIsGivenUpAfterAMinute() {
        listen(module);
        at(9_940);
        ticks(30 * 59);
        at(9_000);
        at(9_940);
        assertThat(landings).hasSize(1);

        ticks(30 * 2);
        at(9_000);
        at(9_940);

        assertThat(landings).hasSize(2);
    }

    @Test
    void anArrivalAfterTheyLeftClearsTheSpeedAndKeepsNothingForThem() {
        FakePlayerKeep store = new FakePlayerKeep();
        restart(store);
        listen(restarted);
        DomainEventBus events = started(restarted);
        restarted.keepIn(store);
        body.ownSpeed = new Vec(3, 0, 0);
        at(9_940);
        leaves(events);
        String key = store.kept.keySet().iterator().next();
        Map<String, Double> speed = store.kept.get(key);

        landed.complete(true);
        assertThat(store.kept).isEmpty();

        // Had something of theirs stayed in memory, it would count as unchanged and the old speed would stay stored.
        store.kept.put(key, speed);
        body.canFloat = false;
        at(0);
        restarted.saveKept();
        assertThat(store.kept).isEmpty();
    }

    @Test
    void aWorldUnloadedSinceItOpenedIsOpenedAgainBeforeTheSurface() {
        listen(module);
        at(9_880);
        assertThat(opens).isEqualTo(1);
        ticks(1);
        assertThat(opens).isEqualTo(1);

        worldLoaded = false;
        ticks(1);

        assertThat(opens).isEqualTo(2);
    }

    private OpenBodies open() {
        PlaceWorlds worlds = new PlaceWorlds(
                places,
                new WorldOpener() {
                    @Override
                    public CompletableFuture<Void> open(PlaceSheet sheet) {
                        opens++;
                        worldLoaded = true;
                        return worldOpening;
                    }

                    @Override
                    public boolean loaded(PlaceSheet sheet) {
                        return worldLoaded;
                    }
                },
                new RecordingLog(),
                new FakeClock());
        return new OpenBodies(places, worlds, (who, node) -> mayLand);
    }

    @Test
    void theMainWorldPullsAndTakesAnybodyIn() {
        Places withEarth = Places.withoutOwners(
                () -> new PlaceCatalog(List.of(space()), List.of(), List.of(), Optional.of(moon())));
        OpenBodies bodies = new OpenBodies(withEarth, null, (who, node) -> false);
        String earth = moon().id();

        assertThat(bodies.way(body.player(), earth)).isEqualTo(OpenBodies.Way.OPEN);
        assertThat(bodies.ready(earth)).isTrue();
    }

    @Test
    void noChangeOfVelocityNextToABodyAtOnePointOneRadii() {
        body.position = new Vec(10_000 + 1.1 * 64, 0, 0);
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(30);

        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));
    }

    @Test
    void noChangeOfVelocityNextToABodyAtTwoRadii() {
        body.position = new Vec(10_128, 0, 0);
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(30);

        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));
    }

    @Test
    void noChangeOfVelocityNextToABodyAtEightRadii() {
        body.position = new Vec(10_512, 0, 0);
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(30);

        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));
    }

    @Test
    void driftKeepsSpeedAndDirection() {
        body.ownSpeed = new Vec(3, 4, 0);
        ticks(90);

        assertThat(body.moving).isEqualTo(new Vec(3, 4, 0));
    }

    @Test
    void zeroDriftSpeedNextToABodyStaysPut() {
        body.position = new Vec(10_128, 0, 0);
        body.ownSpeed = Vec.ZERO;
        ticks(60);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
        assertThat(body.position).isEqualTo(new Vec(10_128, 0, 0));
    }

    @Test
    void aBodyTheyMayNotEnterIsPassedThrough() {
        listen(module);
        mayLand = false;
        body.position = new Vec(10_128, 0, 0);
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(30);

        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));
        assertThat(closed).containsExactly("test:moon false");
    }

    @Test
    void theWayBackNamesTheBodyBetweenPlayerAndHome() {
        listen(module);
        body.canFloat = false;
        body.standing = true;
        body.position = new Vec(0, 0, 0);
        ticks(1);
        body.canFloat = true;
        body.standing = false;
        ticks(1);
        body.position = new Vec(20_000, 0, 0);
        ticks(5);

        assertThat(module.inTheWay(body.player())).contains("test:moon");
    }

    @Test
    void aBodyTheyMayNotEnterIsNotInTheWayBack() {
        listen(module);
        mayLand = false;
        body.canFloat = false;
        body.standing = true;
        body.position = new Vec(0, 0, 0);
        ticks(1);
        body.canFloat = true;
        body.standing = false;
        ticks(1);
        body.position = new Vec(20_000, 0, 0);
        ticks(5);

        assertThat(module.inTheWay(body.player())).isEmpty();
    }

    /** A new module on the same disk. */
    private void restart(FakePlayerKeep store) {
        if (restarted != null) {
            restarted.saveKept();
        }
        DriftModule next = new DriftModule(
                places,
                everyTick -> turn = everyTick,
                open(),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        next.setup(null);
        next.keepIn(store);
        restarted = next;
    }

    @Test
    void theSpeedIsReadOnlyOnceSoItCannotCreepUp() {
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(1);
        body.ownSpeed = new Vec(3, -9, 0);

        ticks(1);

        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));
    }

    @Test
    void aHitChangesTheSpeedForGood() {
        ticks(1);
        body.hit = new Vec(0, 0, 2);
        ticks(1);
        body.hit = Vec.ZERO;

        ticks(30);

        assertThat(body.moving).isEqualTo(new Vec(0, 0, 2));
    }

    @Test
    void standingOnSomethingEndsIt() {
        ticks(1);
        body.canFloat = false;

        ticks(1);

        assertThat(body.moving).isNull();
        assertThat(body.stops).isEqualTo(1);
    }

    @Test
    void anotherWorldEndsItAndTheOldSpeedIsForgotten() {
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(1);
        body.world = "default";
        ticks(5);
        assertThat(body.moving).isNull();
        assertThat(body.stops).isEqualTo(1);

        body.world = "test_space";
        body.ownSpeed = Vec.ZERO;
        ticks(1);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    @Test
    void nobodyFloatsWhereThingsFall() {
        body.world = "test_moon";
        ticks(1);
        body.world = "default";
        ticks(1);

        assertThat(body.moving).isNull();
        assertThat(body.stops).isZero();
    }

    @Test
    void theLastFootholdIsRememberedUntilThePlayerLeaves() {
        body.canFloat = false;
        body.standing = true;
        body.position = new Vec(1, 2, 3);
        ticks(1);
        body.canFloat = true;
        body.standing = false;
        body.position = new Vec(9, 9, 9);
        ticks(1);
        assertThat(module.home(body.player())).contains(new Vec(1, 2, 3));

        body.world = "default";
        ticks(1);
        body.world = "test_space";
        ticks(1);
        assertThat(module.home(body.player())).isEmpty();
    }

    @Test
    void theSafeReturnPutsWhoeverDriftsOffBackOnce() {
        module.returnWhen(() -> true);
        body.canFloat = false;
        body.standing = true;
        ticks(1);
        body.canFloat = true;
        body.standing = false;
        body.ownSpeed = new Vec(3, 0, 0);
        body.position = new Vec(15.5, 0, 0);
        ticks(1);
        assertThat(body.movedTo).isNull();

        body.position = new Vec(16.2, 0, 0);
        ticks(1);
        assertThat(body.position).isEqualTo(Vec.ZERO);
        ticks(30);
        assertThat(body.moving).isNull();

        // The block is gone: they drift on and are not called back again.
        body.movedTo = null;
        ticks(600);
        assertThat(body.position.x()).isGreaterThan(16.2);
        assertThat(body.movedTo).isNull();
    }

    /** On a foothold, then floating and 15.5 blocks off it, as the server runs the module. */
    private void driftingNearTheEdgeOfTheFoothold() {
        body.canFloat = false;
        body.standing = true;
        ticks(1);
        body.canFloat = true;
        body.standing = false;
        body.ownSpeed = new Vec(3, 0, 0);
        body.position = new Vec(15.5, 0, 0);
        ticks(1);
    }

    @Test
    void theSafeReturnSettingReachesTheModuleThroughStartAndIsReadEveryTick() {
        FakePlaceSettings settings = new FakePlaceSettings();
        started(module, settings);
        driftingNearTheEdgeOfTheFoothold();
        settings.safeReturn = true;

        body.position = new Vec(16.2, 0, 0);
        ticks(1);

        assertThat(body.position).isEqualTo(Vec.ZERO);
    }

    @Test
    void theSafeReturnStaysOffThroughStartUntilTheAdminSwitchesItOn() {
        started(module, new FakePlaceSettings());
        driftingNearTheEdgeOfTheFoothold();

        body.position = new Vec(16.2, 0, 0);
        ticks(1);

        assertThat(body.movedTo).isNull();
    }

    @Test
    void theSafeReturnLeavesATripToAnotherStationAlone() {
        module.returnWhen(() -> true);
        body.canFloat = false;
        body.standing = true;
        ticks(1);
        // Moved far away, and not yet standing there.
        body.canFloat = true;
        body.standing = false;
        body.position = new Vec(500, 0, 0);
        ticks(5);
        assertThat(body.movedTo).isNull();

        // The same while already floating.
        body.position = new Vec(1, 0, 0);
        ticks(5);
        body.position = new Vec(900, 0, 0);
        ticks(5);
        assertThat(body.movedTo).isNull();
    }

    @Test
    void withoutTheSafeReturnTheyDriftOn() {
        body.canFloat = false;
        body.standing = true;
        ticks(1);
        body.canFloat = true;
        body.standing = false;
        body.ownSpeed = new Vec(3, 0, 0);
        body.position = new Vec(15.5, 0, 0);
        ticks(1);
        body.position = new Vec(16.2, 0, 0);
        ticks(1);

        assertThat(body.movedTo).isNull();
    }

    @Test
    void thereIsWeightWhereTheStationProvidesIt() {
        module.stationWeight((player, spot) -> spot.x() < 0);
        body.position = new Vec(-1, 0, 0);
        ticks(1);
        assertThat(module.drift(body.player())).isEmpty();

        body.position = new Vec(1, 0, 0);
        ticks(1);
        assertThat(module.drift(body.player())).isPresent();
    }

    @Test
    void stationWeightBrakesOnceAndRoomExitDoesNotRearmTheSameFall() {
        boolean[] running = {true};
        module.stationWeight((player, spot) -> running[0] && spot.x() < 0);
        body.ownSpeed = new Vec(-50, -20, 0);
        body.position = new Vec(20, 0, 0);
        ticks(1);
        body.position = new Vec(-2, 0, 0);
        ticks(2);
        assertThat(body.brakes).isEqualTo(1);
        running[0] = false;
        body.ownSpeed = new Vec(1, -3, 0);
        ticks(1);
        assertThat(body.moving).isEqualTo(new Vec(1, -3, 0));
        running[0] = true;
        ticks(1);
        assertThat(body.landing.filterFall()).isFalse();
        body.position = new Vec(2, 0, 0);
        ticks(1);
        body.position = new Vec(-2, 0, 0);
        ticks(1);
        assertThat(body.landing.filterFall()).isFalse();
    }

    @Test
    void aFloorStillHoldsAfterTheDoorOpensUntilTheyStepOff() {
        boolean[] closed = {true};
        module.stationWeight((player, spot) -> closed[0]);
        body.standing = true;
        body.canFloat = false;
        ticks(1);
        closed[0] = false;
        ticks(3);
        assertThat(body.moving).isNull();
        body.standing = false;
        body.canFloat = true;
        ticks(1);
        assertThat(body.moving).isNotNull();
    }

    @Test
    void steeringOnlyWorksWhileFloating() {
        module.steer(body.player(), new Vec(1, 0, 0));
        assertThat(module.drift(body.player())).isEmpty();

        ticks(1);
        module.steer(body.player(), new Vec(1, 0, 0));
        ticks(1);

        assertThat(body.moving).isEqualTo(new Vec(1, 0, 0));
    }

    /** The server still says "on ground" for a while after a world change, and the player falls meanwhile. */
    @Test
    void whoeverIsPutInSpaceIsHeldAtRestThoughTheGroundStateIsOld() {
        module.rest(body.player(), body.feet());
        body.canFloat = false;
        body.standing = true;
        body.ownSpeed = new Vec(0, -129, 0);
        ticks(1);
        body.position = new Vec(0, -2, 0);
        ticks(30);

        assertThat(body.moving).isEqualTo(Vec.ZERO);

        body.canFloat = true;
        body.standing = false;
        ticks(30);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    @Test
    void floatingThatStartsLateAfterArrivingStartsAtRest() {
        module.rest(body.player(), body.feet());
        body.canFloat = false;
        body.ownSpeed = new Vec(0, -129, 0);
        ticks(30);
        body.position = new Vec(0, -256, 0);
        body.canFloat = true;
        ticks(1);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    @Test
    void jumpingOrWalkingOffADeckAfterArrivingKeepsTheSpeed() {
        for (Vec moved : List.of(new Vec(0, 1, 0), new Vec(3, 0, 0))) {
            body.position = Vec.ZERO;
            body.canFloat = false;
            body.standing = true;
            module.rest(body.player(), body.feet());
            ticks(1);
            body.position = moved;
            ticks(1);
            body.canFloat = true;
            body.standing = false;
            body.ownSpeed = new Vec(3, 1, 0);
            ticks(1);

            assertThat(body.moving).isEqualTo(new Vec(3, 1, 0));

            body.canFloat = false;
            body.standing = true;
            ticks(1);
        }
    }

    @Test
    void aTripStopsADrifterWhoStaysInTheSameWorld() {
        body.ownSpeed = new Vec(3, 1, 0);
        ticks(30);
        body.position = new Vec(500, 0, 0);
        module.rest(body.player(), body.feet());
        ticks(1);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            turn.take(body, TICK);
            if (body.moving != null) {
                body.position = body.position.plus(body.moving.times(TICK));
            }
        }
    }

    private static PlaceSheet space() {
        PlaceSheet bare = place("test:space", true);
        return with(bare, bare.gravity(), List.of(new Body("test:moon", new Vec(10_000, 0, 0), 64)));
    }

    private static PlaceSheet moon() {
        return with(place("test:moon", false), new Fact.Known<>(1.62, "test", Optional.empty(), true), List.of());
    }

    private static PlaceSheet with(PlaceSheet bare, Fact<Double> gravity, List<Body> bodies) {
        return new PlaceSheet(
                bare.id(),
                bare.name(),
                bare.terrain(),
                bare.weather(),
                gravity,
                bare.pressure(),
                bare.air(),
                bare.temperatureMin(),
                bare.temperatureMax(),
                bare.dayLength(),
                bare.sunlight(),
                bare.radiation(),
                bare.floating(),
                bodies);
    }

    private static PlaceSheet place(String id, boolean floating) {
        Fact<Double> unknown = new Fact.Unknown<>("");
        return new PlaceSheet(
                id,
                id,
                "none",
                "sky",
                unknown,
                unknown,
                new Fact.Unknown<>(""),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                floating,
                List.of());
    }
}
