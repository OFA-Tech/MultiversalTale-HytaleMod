package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoublePredicate;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.api.GhostsApi;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.event.StationClosed;
import net.ofatech.multiversaltale.domain.event.StationCreated;
import net.ofatech.multiversaltale.domain.event.StationTransferred;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Purse;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.domain.result.Result;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.Lang;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StationsTest {

    private static final PlaceSheet SPACE = space();

    private final PlayerId ana = PlayerId.of(UUID.randomUUID());
    private final PlayerId bo = PlayerId.of(UUID.randomUUID());
    private final PlayerId cy = PlayerId.of(UUID.randomUUID());
    private final PlayerId admin = PlayerId.of(UUID.randomUUID());

    private final Store store = new Store();
    private final Claims claims = new Claims();
    private final Deck deck = new Deck();
    private final Wallet wallet = new Wallet();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private boolean allowed = true;
    private boolean fighting;
    private boolean opens = true;
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final RecordingLog log = new RecordingLog();
    private Stations stations;
    private SpaceAreas areas;
    private Rooms rooms;
    private FakeClock clock;

    @BeforeEach
    void start() {
        Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(SPACE), List.of()));
        PlaceWorlds worlds = new PlaceWorlds(
                places,
                sheet -> opens
                        ? CompletableFuture.completedFuture(null)
                        : CompletableFuture.failedFuture(new IllegalStateException("no")),
                new RecordingLog(),
                new FakeClock());
        clock = new FakeClock();
        rooms = new Rooms(places, clock, Runnable::run);
        areas = new SpaceAreas(places, movers(), (world, space) -> grid, null, null);
        stations = new Stations(
                store,
                deck,
                wallet,
                places,
                worlds,
                (player, permission) -> permission.endsWith(".admin") ? player.equals(admin) : allowed,
                log,
                events,
                areas,
                rooms);
        stations.use(player -> fighting, settings, claims);
        wallet.iron.put(ana, 40);
        wallet.copper.put(ana, 20);
    }

    @Test
    void onlyTrustedMembersSwitchAndEitherLoadedGeneratorCanRun() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        Spot next = new Spot(at.world(), at.x() + 1, at.y(), at.z());
        var blocks = new GravityBlocks();
        var gravity = new StationGravity(stations, null, null, null, blocks, new FakeClock(), null);
        gravity.load(at, false);
        gravity.load(next, true);
        assertThat(gravity.switchAt(cy, at, true).error().code()).isEqualTo("Gravity.Trust");
        assertThat(gravity.switchAt(admin, at, true).isFailure()).isTrue();
        assertThat(gravity.status(station.id()))
                .containsEntry(at, net.ofatech.multiversaltale.api.StationsApi.Gravity.OFF);
        assertThat(gravity.covering(at)).isEqualTo(station.id());
        stations.invite(ana, station.id(), bo);
        assertThat(gravity.switchAt(bo, at, true).isSuccess()).isTrue();
        assertThat(blocks.saved).containsEntry(at, true);
        gravity.unload(next);
        assertThat(gravity.covering(at)).isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), at.x(), at.y() - 32, at.z())))
                .isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), at.x(), at.y() + 32, at.z())))
                .isNull();
        assertThat(gravity.covering(new Spot(at.world(), 992, at.y(), -32))).isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), 1088, at.y(), 0))).isNull();
        assertThat(gravity.covering(new Spot(at.world(), 1024, at.y(), 64))).isNull();
        gravity.unload(at);
        assertThat(gravity.covering(at)).isNull();
        gravity.load(at, blocks.saved.get(at));
        assertThat(gravity.covering(at)).isEqualTo(station.id());
        gravity.worldClosed(at.world());
        assertThat(gravity.covering(at)).isNull();
    }

    @Test
    void permanentClosureAndUnloadingStopEvenAStillSwitchedOnGenerator() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var gravity = new StationGravity(stations, null, null, null, blocks, new FakeClock(), null);
        gravity.load(at, true);
        assertThat(gravity.covering(at)).isEqualTo(station.id());
        assertThat(stations.close(ana, station.id()).isSuccess()).isTrue();
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isNull();
        assertThat(gravity.mayPlace(at)).isFalse();
        assertThat(gravity.switchAt(ana, at, true).isFailure()).isTrue();
    }

    @Test
    void powerRequiresAFullFreshIntervalAndStopsWhenDeliveryStops() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var clock = new FakeClock();
        var gravity = new StationGravity(stations, null, null, null, blocks, clock, null);
        gravity.load(at, true);
        gravity.power(true, true);
        gravity.delivered(at, 100);
        assertThat(gravity.covering(at)).isNull();
        assertThat(gravity.wants(at)).isEqualTo(100);
        gravity.delivered(at, 89);
        assertThat(gravity.covering(at)).isNull();
        clock.now = clock.now.plusSeconds(1);
        gravity.wants(at);
        gravity.delivered(at, 100);
        assertThat(gravity.covering(at)).isEqualTo(station.id());
        clock.now = clock.now.plusSeconds(1); // now = T0 + 2s, still within the 1.5s grace
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());
        clock.now = clock.now.plusMillis(600); // now = T0 + 2600ms, past the grace
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isNull();
        gravity.power(true, false);
        assertThat(gravity.wants(at)).isZero();
        assertThat(gravity.switchAt(ana, at, true).isFailure()).isTrue();
    }

    @Test
    void deliveriesMoreThanOneSecondApartKeepWeightThroughTheGrace() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var clock = new FakeClock();
        var gravity = new StationGravity(stations, null, null, null, blocks, clock, null);
        gravity.load(at, true);
        gravity.power(true, true);
        gravity.wants(at); // asked = T0
        gravity.delivered(at, 100); // until = T0 + 1500ms

        clock.now = clock.now.plusMillis(500);
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());

        gravity.wants(at);
        clock.now = clock.now.plusMillis(600); // now = T0 + 1100ms, past a 1s interval
        gravity.delivered(at, 100);
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());

        clock.now = clock.now.plusMillis(1000); // now = T0 + 2100ms, the old 1s boundary
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());

        gravity.wants(at);
        clock.now = clock.now.plusMillis(100); // now = T0 + 2200ms
        gravity.delivered(at, 100);
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());
    }

    @Test
    void coverageFootprintIsThreeByThreeChunksWithYEdges() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var gravity = new StationGravity(stations, null, null, null, blocks, new FakeClock(), null);
        gravity.load(at, true);

        // Y edges: deck top is 121, covered from Y=89 (included) to Y=153 (excluded)
        assertThat(gravity.covering(new Spot(at.world(), at.x(), 88.99, at.z())))
                .isNull();
        assertThat(gravity.covering(new Spot(at.world(), at.x(), 89.0, at.z()))).isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), at.x(), 151.99, at.z())))
                .isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), at.x(), 152.99, at.z())))
                .isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), at.x(), 153.0, at.z())))
                .isNull();

        // X/Z footprint: 3x3 chunks of 32 around the station's middle chunk.
        // Station 0 is at x=1024 (chunk 32), z=0 (chunk 0), so covered x = [992, 1088), z = [-32, 64).
        double west = 992;
        double east = 1088;
        double south = -32;
        double north = 64;
        double midX = (west + east) / 2;
        double midZ = (south + north) / 2;

        // Inside: edges and corners
        assertThat(gravity.covering(new Spot(at.world(), west, at.y(), midZ))).isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), east - 0.01, at.y(), midZ)))
                .isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), midX, at.y(), south))).isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), midX, at.y(), north - 0.01)))
                .isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), west, at.y(), south))).isEqualTo(station.id());
        assertThat(gravity.covering(new Spot(at.world(), east - 0.01, at.y(), north - 0.01)))
                .isEqualTo(station.id());

        // Outside
        assertThat(gravity.covering(new Spot(at.world(), west - 0.01, at.y(), midZ)))
                .isNull();
        assertThat(gravity.covering(new Spot(at.world(), east, at.y(), midZ))).isNull();
        assertThat(gravity.covering(new Spot(at.world(), midX, at.y(), south - 0.01)))
                .isNull();
        assertThat(gravity.covering(new Spot(at.world(), midX, at.y(), north))).isNull();
    }

    @Test
    void placementOutsideTheVolumeIsRefused() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var gravity = new StationGravity(stations, null, null, null, blocks, new FakeClock(), null);
        gravity.load(at, true);

        // Below the footprint
        assertThat(gravity.mayPlace(new Spot(at.world(), at.x(), 88, at.z()))).isFalse();
        // Above the footprint
        assertThat(gravity.mayPlace(new Spot(at.world(), at.x(), 153, at.z()))).isFalse();
        // Outside the X/Z footprint
        assertThat(gravity.mayPlace(new Spot(at.world(), at.x() + 64, at.y(), at.z())))
                .isFalse();
        // Inside the footprint
        assertThat(gravity.mayPlace(at)).isTrue();
    }

    @Test
    void eachGeneratorDrawsItsOwnPower() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        Spot next = new Spot(at.world(), at.x() + 32, at.y(), at.z());
        var blocks = new GravityBlocks();
        var clock = new FakeClock();
        var gravity = new StationGravity(stations, null, null, null, blocks, clock, null);
        gravity.load(at, true);
        gravity.load(next, true);
        gravity.power(true, true);

        // Each enabled eligible generator draws its own 100 W.
        assertThat(gravity.wants(at)).isEqualTo(100);
        assertThat(gravity.wants(next)).isEqualTo(100);

        // Powering only one generator still covers the whole station footprint.
        gravity.delivered(at, 100);
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());
        assertThat(gravity.covering(next)).isEqualTo(station.id());

        // Switching the first off stops its demand; the second still draws.
        gravity.switchAt(ana, at, false);
        assertThat(gravity.wants(at)).isZero();
        assertThat(gravity.wants(next)).isEqualTo(100);
    }

    @Test
    void staleDeliveryBeforeLoadOrReEnableIsIgnored() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var clock = new FakeClock();
        var gravity = new StationGravity(stations, null, null, null, blocks, clock, null);
        gravity.load(at, true);
        gravity.power(true, true);

        // A delivery arrives before wants() has ever been asked: stale, ignored
        gravity.delivered(at, 100);
        assertThat(gravity.covering(at)).isNull();

        gravity.wants(at); // asked = now
        gravity.delivered(at, 100); // fresh, until = now + 1500ms
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());

        // Re-enable clears the old until: a delivery from before re-enable is stale
        clock.now = clock.now.plusMillis(1000);
        gravity.power(true, false);
        gravity.power(true, true);
        gravity.delivered(at, 100); // this was "delivered" before re-enable, but wants clears asked
        assertThat(gravity.covering(at)).isNull();
    }

    @Test
    void partialDeliverySwitchesOffAtOnce() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var clock = new FakeClock();
        var gravity = new StationGravity(stations, null, null, null, blocks, clock, null);
        gravity.load(at, true);
        gravity.power(true, true);
        gravity.wants(at);
        gravity.delivered(at, 89);
        assertThat(gravity.covering(at)).isNull();
        // Uneven ticks leave a fully powered generator a few joules short of its second.
        gravity.wants(at);
        gravity.delivered(at, 90);
        assertThat(gravity.covering(at)).isEqualTo(station.id());
    }

    @Test
    void aSwitchedOnGeneratorWaitsForPowerWhenItLoadsAndIsForgottenWithItsWorld() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var gravity = new StationGravity(stations, null, null, null, new GravityBlocks(), new FakeClock(), null);
        gravity.power(true, true);
        gravity.load(at, true);
        assertThat(gravity.covering(at)).isNull();
        gravity.wants(at);
        gravity.delivered(at, 100);
        assertThat(gravity.covering(at)).isEqualTo(station.id());

        gravity.worldClosed(at.world());
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isNull();
        assertThat(gravity.wants(at)).isZero();
    }

    @Test
    void restartDoesNotRestorePowerFromSavedSwitch() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var clock = new FakeClock();
        var gravity = new StationGravity(stations, null, null, null, blocks, clock, null);
        gravity.load(at, true);
        gravity.power(true, true);
        gravity.wants(at);
        gravity.delivered(at, 100);
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());

        // Simulate restart: power link comes back, but until was cleared by power()
        clock.now = clock.now.plusMillis(2000);
        gravity.power(true, false);
        gravity.power(true, true);
        gravity.wants(at); // asked = now, until = null
        assertThat(gravity.covering(at)).isNull(); // no fresh delivery yet

        gravity.delivered(at, 100);
        gravity.tick(at.world());
        assertThat(gravity.covering(at)).isEqualTo(station.id());
    }

    @Test
    void nonTrustedRefusedViaAPI() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        var blocks = new GravityBlocks();
        var gravity = new StationGravity(stations, null, null, null, blocks, new FakeClock(), null);
        gravity.load(at, true);

        assertThat(gravity.switchAt(cy, at, true).error().code()).isEqualTo("Gravity.Trust");
        assertThat(gravity.switchAt(admin, at, true).isFailure()).isTrue();
        assertThat(gravity.switchAt(bo, at, true).isFailure()).isTrue();
    }

    @Test
    void trustRemovedJustBeforeSwitchIsRefused() {
        Station station = create(ana, "Gravity").value();
        Spot at = stations.arrival(station).orElseThrow();
        stations.invite(ana, station.id(), bo);
        assertThat(gravityOf(at, bo, true).isSuccess()).isTrue();

        stations.remove(ana, station.id(), bo);
        assertThat(gravityOf(at, bo, true).isFailure()).isTrue();
    }

    private Result<Void> gravityOf(Spot block, PlayerId actor, boolean on) {
        var blocks = new GravityBlocks();
        var gravity = new StationGravity(stations, null, null, null, blocks, new FakeClock(), null);
        gravity.load(block, true);
        return gravity.switchAt(actor, block, on);
    }

    private static final class GravityBlocks implements net.ofatech.multiversaltale.domain.ports.game.GravityBlocks {
        private final Map<Spot, Boolean> saved = new HashMap<>();

        @Override
        public void connect(Rules rules) {}

        @Override
        public boolean save(Spot block, boolean on) {
            saved.put(block, on);
            return true;
        }
    }

    private Result<Station> create(PlayerId who, String name) {
        return stations.create(who, name).join();
    }

    private Spot feet;

    private Movers movers() {
        return new NoMovers() {
            @Override
            public Optional<Spot> feet(PlayerId player) {
                return Optional.ofNullable(feet);
            }
        };
    }

    /** Blocks of the grid that are some body's, or past its end. */
    private DoublePredicate taken = x -> false;

    private final SpaceLayout grid = new SpaceLayout() {
        @Override
        public Optional<Block> block(String area, Vec local) {
            return Optional.empty();
        }

        @Override
        public Optional<Local> local(Block block) {
            return Optional.empty();
        }

        @Override
        public double room(String area) {
            return 0;
        }

        @Override
        public boolean free(double x, double z, double radius) {
            return !taken.test(x);
        }
    };

    @Test
    void aSpotInABodysAreaIsSkippedAndAFullGridRefuses() {
        areas.build(Optional.empty());
        taken = x -> x == StationGrid.x(0);
        assertThat(made().spot()).isEqualTo(1);

        taken = x -> true;
        PlayerId late = PlayerId.of(UUID.randomUUID());
        wallet.iron.put(late, 40);
        wallet.copper.put(late, 20);
        assertThat(create(late, "Late").error().code()).isEqualTo("Station.NoRoom");
        assertThat(wallet.iron.get(late)).isEqualTo(40);
        assertThat(stations.all()).hasSize(1);
    }

    @Test
    void aStationMadeOnAStationsDeckGoesWithTheSameBody() {
        Station first = made();
        assertThat(first.link()).isEqualTo("multiversaltale:moon");
        Station moved = new Station(
                first.id(),
                first.spot(),
                first.name(),
                first.owner(),
                first.members(),
                first.state(),
                first.claim(),
                "multiversaltale:mars");
        store.save(moved);
        feet = new Spot(SPACE.worldName(), StationGrid.x(moved.spot()), 64, StationGrid.z(moved.spot()));

        PlayerId visitor = PlayerId.of(UUID.randomUUID());
        wallet.iron.put(visitor, 40);
        wallet.copper.put(visitor, 20);
        assertThat(create(visitor, "Second").value().link()).isEqualTo("multiversaltale:mars");
    }

    @Test
    void aStationMadeOnTheDeckOfOneThatStaysStillStillFollowsABody() {
        Station first = made();
        Station still =
                first.following("", Optional.of(new net.ofatech.multiversaltale.domain.model.place.Vec(1, 0, 1)));
        store.save(still);
        feet = new Spot(SPACE.worldName(), StationGrid.x(still.spot()), 64, StationGrid.z(still.spot()));

        PlayerId visitor = PlayerId.of(UUID.randomUUID());
        wallet.iron.put(visitor, 40);
        wallet.copper.put(visitor, 20);
        assertThat(create(visitor, "Second").value().link()).isEqualTo("multiversaltale:moon");
    }

    private Station made() {
        return create(ana, "Home").value();
    }

    private String refusal(Result<?> result) {
        assertThat(result.isFailure()).isTrue();
        return result.error().code();
    }

    private void nothingHappened() {
        assertThat(store.all()).isEmpty();
        assertThat(claims.made).isEmpty();
        assertThat(deck.placed).isEmpty();
        assertThat(wallet.iron).containsEntry(ana, 40);
        assertThat(wallet.copper).containsEntry(ana, 20);
    }

    static GhostsApi ghost(boolean is) {
        return new GhostsApi() {
            @Override
            public boolean isGhost(PlayerId player) {
                return is;
            }

            @Override
            public CompletableFuture<Revived> revive(PlayerId player) {
                return CompletableFuture.completedFuture(Revived.NOT_A_GHOST);
            }
        };
    }

    @Test
    void aStationIsSavedClaimedBuiltAndPaid() {
        Station station = made();

        assertThat(station.link()).isEqualTo("multiversaltale:moon");

        assertThat(store.all()).containsExactly(station);
        assertThat(station.state()).isEqualTo(Station.State.OPEN);
        assertThat(claims.made).containsOnlyKeys(station.claim());
        assertThat(claims.kept.get(station.claim())).isEqualTo(station);
        assertThat(deck.placed)
                .containsExactly(new Spot("multiversaltale_open_space", StationGrid.x(0), 120, StationGrid.z(0)));
        assertThat(wallet.iron).containsEntry(ana, 0);
        assertThat(wallet.copper).containsEntry(ana, 0);
    }

    @Test
    void aClaimThatRefusesTrustStopsTheBuildingWithNothingLostOrLeft() {
        claims.trusts = station -> false;

        Result<Station> made = stations.create(ana, "Home").join();

        assertThat(made.error().code()).isEqualTo("Station.ClaimRefused");
        assertThat(wallet.iron).containsEntry(ana, 40);
        assertThat(wallet.copper).containsEntry(ana, 20);
        assertThat(store.all()).isEmpty();
        assertThat(claims.made).isEmpty();
    }

    @Test
    void anInviteTheClaimRefusesIsUndoneAndSaidSo() {
        Station station = made();
        claims.trusts = one -> one.members().isEmpty();

        Result<Station> invited = stations.invite(ana, station.id(), bo);

        assertThat(invited.isSuccess()).isFalse();
        assertThat(invited.error().code()).isEqualTo("Station.ClaimRefused");
        assertThat(store.all().getFirst().members()).isEmpty();
        assertThat(claims.kept.get(station.claim()).members()).isEmpty();
    }

    @Test
    void aHandOverTheClaimRefusesIsUndoneAndNobodyIsTold() {
        Station station = made();
        stations.invite(ana, station.id(), bo);
        List<Object> heard = new ArrayList<>();
        events.subscribe(StationTransferred.class, heard::add);
        claims.trusts = one -> !one.owner().equals(bo);

        Result<Station> handed = stations.handOver(ana, station.id(), bo);

        assertThat(handed.isSuccess()).isFalse();
        assertThat(handed.error().code()).isEqualTo("Station.ClaimRefused");
        assertThat(store.all().getFirst().owner()).isEqualTo(ana);
        assertThat(heard).isEmpty();
    }

    @Test
    void aMemberCanStillBeRemovedWhileTheClaimRefusesSomething() {
        Station station = made();
        stations.invite(ana, station.id(), bo);
        claims.trusts = one -> false;

        assertThat(stations.remove(ana, station.id(), bo).isSuccess()).isTrue();
        assertThat(store.all().getFirst().members()).isEmpty();
    }

    @Test
    void aRemovalTheClaimRefusesIsKeptAndTriedAgainUntilItAgrees() {
        Station station = made();
        stations.invite(ana, station.id(), bo);
        claims.trusts = refusingOnce();

        assertThat(stations.remove(ana, station.id(), bo).isSuccess()).isTrue();
        assertThat(stations.behind(station.id())).isTrue();
        assertThat(claims.kept.get(station.claim()).members()).containsExactly(bo);

        stations.catchUp();

        assertThat(stations.behind(station.id())).isFalse();
        assertThat(claims.kept.get(station.claim()).members()).isEmpty();
    }

    @Test
    void aClaimThatCouldNotFollowAtStartIsTriedAgain() {
        Station station = made();
        claims.trusts = refusingOnce();

        stations.recover();
        assertThat(stations.behind(station.id())).isTrue();
        stations.catchUp();

        assertThat(stations.behind(station.id())).isFalse();
    }

    static Predicate<Station> refusingOnce() {
        AtomicInteger refusals = new AtomicInteger(1);
        return station -> refusals.getAndDecrement() <= 0;
    }

    @Test
    void thePageAndTheCommandShowTheAdminsPrice() {
        settings.stationIron = 7;
        settings.stationCopper = 3;
        StationModule module = new StationModule(
                stations,
                null,
                null,
                null,
                null,
                null,
                (player, key) -> Lang.read("en-US").get(key),
                turn -> {},
                null,
                ghost(false),
                null,
                null,
                null,
                rooms,
                clock);

        assertThat(module.price(ana)).isEqualTo("A station costs 7 iron bars and 3 copper bars.");
    }

    @Test
    void aGhostChangesNoStation() {
        made();
        Station before = store.all().getFirst();
        StationModule module = new StationModule(
                stations,
                null,
                null,
                null,
                null,
                null,
                (player, key) -> key,
                turn -> {},
                null,
                ghost(true),
                null,
                null,
                null,
                rooms,
                clock);

        String no = "multiversaltale.station.ghost";
        assertThat(module.create(ana, "Second")).isCompletedWithValue(no);
        assertThat(module.rename(ana, before.id(), "Far")).isEqualTo(no);
        assertThat(module.invite(ana, before.id(), PlayerId.of(UUID.randomUUID())))
                .isEqualTo(no);
        assertThat(module.remove(ana, before.id(), ana)).isEqualTo(no);
        assertThat(module.handOver(ana, before.id(), ana)).isEqualTo(no);
        assertThat(module.close(ana, before.id())).isEqualTo(no);
        assertThat(store.all()).containsExactly(before);
    }

    @Test
    void thePriceTheAdminSetIsWhatIsCharged() {
        settings.stationIron = 7;
        settings.stationCopper = 3;

        made();

        assertThat(wallet.iron).containsEntry(ana, 33);
        assertThat(wallet.copper).containsEntry(ana, 17);
    }

    @Test
    void otherModsSeeOpenStationsAsAListByPlaceAndByPlayer() {
        Station station = made();
        stations.invite(ana, station.id(), bo);
        StationService api = new StationService(stations, null, null);
        Station open = store.all().getFirst();
        String world = SPACE.worldName();

        assertThat(api.list()).containsExactly(open);
        assertThat(api.of(ana)).containsExactly(open);
        assertThat(api.of(bo)).containsExactly(open);
        assertThat(api.of(cy)).isEmpty();
        // Station 0 is at x 1024, z 0: chunks 31 to 33 and -1 to 1.
        assertThat(api.at(new Spot(world, 992, 0, -32))).contains(open);
        assertThat(api.at(new Spot(world, 1087.9, 300, 63.9))).contains(open);
        assertThat(api.at(new Spot(world, 991.9, 120, 0))).isEmpty();
        assertThat(api.at(new Spot(world, 1088, 120, 0))).isEmpty();
        assertThat(api.at(new Spot(world, 1024, 120, -32.1))).isEmpty();
        assertThat(api.at(new Spot(world, 1024, 120, 64))).isEmpty();
        assertThat(api.at(new Spot("default", 1024, 120, 0))).isEmpty();

        stations.close(ana, station.id());

        assertThat(api.list()).isEmpty();
        assertThat(api.of(ana)).isEmpty();
        assertThat(api.at(new Spot(world, 1024, 120, 0))).isEmpty();
    }

    @Test
    void otherModsAreToldOfAStationMadeHandedOverAndClosed() {
        List<Object> heard = new ArrayList<>();
        events.subscribe(StationCreated.class, heard::add);
        events.subscribe(StationTransferred.class, heard::add);
        events.subscribe(StationClosed.class, heard::add);

        Station station = made();
        stations.invite(ana, station.id(), bo);
        stations.handOver(ana, station.id(), bo);
        stations.close(bo, station.id());

        assertThat(heard)
                .containsExactly(
                        new StationCreated(station.id(), ana),
                        new StationTransferred(station.id(), bo),
                        new StationClosed(station.id(), bo));
    }

    @Test
    void oneBarTooFewTakesAndMakesNothing() {
        wallet.copper.put(ana, 19);

        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Price");

        assertThat(store.all()).isEmpty();
        assertThat(claims.made).isEmpty();
        assertThat(wallet.iron).containsEntry(ana, 40);
    }

    @Test
    void whatIsCheckedFirstRefuses() {
        allowed = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.NotAllowed");
        allowed = true;
        fighting = true;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.InFight");
        fighting = false;
        claims.working = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Claims");
        claims.working = true;
        store.readable = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Unreadable");
        store.readable = true;
        assertThat(refusal(create(ana, "  "))).isEqualTo("Station.BadName");
        assertThat(refusal(create(ana, "a".repeat(33)))).isEqualTo("Station.BadName");
        assertThat(refusal(create(ana, "a\nb"))).isEqualTo("Station.BadName");
        nothingHappened();
    }

    @Test
    void aNameOfExactly32LettersIsTaken() {
        assertThat(create(ana, "a".repeat(32))).isInstanceOf(Result.Success.class);
    }

    @Test
    void aFailureAtEachStepUndoesTheEarlierOnesAndTakesNothing() {
        opens = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Unavailable");
        opens = true;
        start();
        claims.refuses = true;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.ClaimRefused");
        nothingHappened();
        claims.refuses = false;
        deck.places = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Failed");
        nothingHappened();
        deck.places = true;
        wallet.takes = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Price");
        nothingHappened();
        wallet.takes = true;
        store.savesLeft = 0;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.NotSaved");
        nothingHappened();
    }

    @Test
    void aSpotWithSomethingOnItIsLeftAloneAndTheNextOneTaken() {
        start();
        deck.found.add(StationDeck.Outcome.TAKEN);

        Station station = made();

        assertThat(station.spot()).isEqualTo(1);
        assertThat(store.all()).containsExactly(station);
        assertThat(claims.made).containsOnlyKeys(station.claim());
        assertThat(deck.removed).isEmpty();
    }

    @Test
    void afterFiveTakenSpotsItIsRefusedAndNothingIsPaid() {
        start();
        deck.found.addAll(Collections.nCopies(5, StationDeck.Outcome.TAKEN));

        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.NoClearSpot");
        nothingHappened();
        assertThat(deck.removed).isEmpty();
    }

    @Test
    void aBuildThatWroteNoDeckEmptiesNoBlocks() {
        start();
        deck.places = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Failed");
        deck.places = true;
        store.savesLeft = 1;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.NotSaved");

        assertThat(deck.removed).isEmpty();
    }

    @Test
    void theDeckACrashLeftStaysAndTheLogSaysWhere() {
        start();
        store.save(new Station("half", 3, "Home", ana, Set.of(), Station.State.MAKING, "", "multiversaltale:moon"));

        stations.recover();

        assertThat(deck.removed).isEmpty();
        assertThat(store.all()).isEmpty();
        Spot middle = Stations.middle(SPACE.worldName(), 3);
        assertThat(log.lines)
                .anyMatch(line -> line.contains(
                        "stays at " + (int) middle.x() + " " + (int) middle.y() + " " + (int) middle.z()));
    }

    @Test
    void oneStationEachUntilItIsClosed() {
        Station first = made();
        wallet.iron.put(ana, 40);
        wallet.copper.put(ana, 20);

        assertThat(refusal(create(ana, "Two"))).isEqualTo("Station.Limit");
        assertThat(stations.close(ana, first.id()).isSuccess()).isTrue();
        Station second = create(ana, "Two").value();

        assertThat(second.spot()).isEqualTo(1);
    }

    @Test
    void aHigherStationLimitLetsAPlayerOwnMoreThanOne() {
        settings.stationLimit = 2;
        Station first = made();
        wallet.iron.put(ana, 40);
        wallet.copper.put(ana, 20);

        Station second = create(ana, "Two").value();

        assertThat(second.spot()).isEqualTo(1);
        assertThat(stations.owned(ana)).hasSize(2);
    }

    @Test
    void aSecondPressWhileTheFirstIsStillBeingMadeIsRefused() {
        wallet.later = new CompletableFuture<>();
        stations.create(ana, "Home");

        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Busy");
    }

    @Test
    void closingKeepsTheClaimForUsingAndTouchesNoBlock() {
        Station station = made();
        stations.invite(ana, station.id(), bo);

        assertThat(stations.close(ana, station.id()).isSuccess()).isTrue();

        Station closed = store.all().getFirst();
        assertThat(closed.state()).isEqualTo(Station.State.CLOSED);
        assertThat(claims.kept.get(station.claim())).isEqualTo(closed);
        assertThat(claims.made).containsKey(station.claim());
        assertThat(deck.removed).isEmpty();
        assertThat(refusal(stations.rename(ana, station.id(), "New"))).isEqualTo("Station.Unknown");
    }

    @Test
    void onlyTheOwnerOrAnAdminChangesAStationAndAMemberMayOnlyLeave() {
        Station station = made();
        String id = station.id();
        stations.invite(ana, id, bo);

        for (PlayerId other : List.of(bo, cy)) {
            assertThat(refusal(stations.rename(other, id, "Mine"))).isEqualTo("Station.NotYours");
            assertThat(refusal(stations.invite(other, id, cy))).isEqualTo("Station.NotYours");
            assertThat(refusal(stations.handOver(other, id, bo))).isEqualTo("Station.NotYours");
            assertThat(refusal(stations.close(other, id))).isEqualTo("Station.NotYours");
        }
        assertThat(refusal(stations.remove(cy, id, bo))).isEqualTo("Station.NotYours");
        assertThat(stations.remove(bo, id, bo).isSuccess()).isTrue();
        assertThat(stations.rename(admin, id, "Fine").isSuccess()).isTrue();
        assertThat(claims.kept.get(station.claim()).name()).isEqualTo("Fine");
        assertThat(claims.kept.get(station.claim()).members()).isEmpty();
    }

    @Test
    void atMostEightMembers() {
        String id = made().id();
        assertThat(Station.MOST_MEMBERS).isEqualTo(8);
        for (int n = 0; n < Station.MOST_MEMBERS; n++) {
            assertThat(stations.invite(ana, id, PlayerId.of(UUID.randomUUID())).isSuccess())
                    .isTrue();
        }

        assertThat(refusal(stations.invite(ana, id, cy))).isEqualTo("Station.Full");
        assertThat(refusal(stations.invite(ana, id, ana))).isEqualTo("Station.Already");
    }

    @Test
    void aStationGoesOnlyToAMemberWhoHasRoomForIt() {
        String id = made().id();
        assertThat(refusal(stations.handOver(ana, id, bo))).isEqualTo("Station.NotMember");
        stations.invite(ana, id, bo);
        wallet.iron.put(bo, 40);
        wallet.copper.put(bo, 20);
        Station theirs = create(bo, "Theirs").value();

        assertThat(refusal(stations.handOver(ana, id, bo))).isEqualTo("Station.Limit");
        stations.close(bo, theirs.id());
        assertThat(stations.handOver(ana, id, bo).isSuccess()).isTrue();

        assertThat(stations.owned(bo)).map(Station::id).containsExactly(id);
        assertThat(stations.owned(ana)).isEmpty();
    }

    @Test
    void aStationACrashLeftHalfMadeIsRemovedWithItsClaimAndTheOthersAreClaimedRight() {
        Station good = made();
        Station half = new Station(
                "half", 1, "Half", bo, java.util.Set.of(), Station.State.MAKING, "", "multiversaltale:moon");
        store.save(half);
        Spot middle = Stations.middle(SPACE.worldName(), 1);
        claims.made.put("orphan", "Half@" + middle.x());
        claims.kept.clear();

        stations.recover();

        assertThat(store.all()).containsExactly(good);
        assertThat(claims.made).containsOnlyKeys(good.claim());
        assertThat(claims.kept).containsOnlyKeys(good.claim());
    }

    static PlaceSheet space() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "multiversaltale:open_space",
                "name",
                "none",
                "weather",
                unknown,
                unknown,
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                true,
                List.of());
    }

    static final class Store implements StationStore {
        private final Map<String, Station> stations = new LinkedHashMap<>();
        private boolean readable = true;
        private int savesLeft = Integer.MAX_VALUE;
        private int spot;

        @Override
        public boolean readable() {
            return readable;
        }

        @Override
        public List<Station> all() {
            return List.copyOf(stations.values());
        }

        @Override
        public OptionalInt takeSpot(IntPredicate fits) {
            return OptionalInt.of(skipSpot(fits));
        }

        @Override
        public int skipSpot(IntPredicate fits) {
            while (spot < StationGrid.END && !fits.test(spot)) {
                spot++;
            }
            return spot < StationGrid.END ? spot++ : FULL;
        }

        @Override
        public boolean save(Station station) {
            if (savesLeft == 0) {
                return false;
            }
            savesLeft--;
            stations.put(station.id(), station);
            return true;
        }

        @Override
        public boolean saveAll(List<Station> changed) {
            if (savesLeft == 0) {
                return false;
            }
            savesLeft--;
            changed.forEach(station -> stations.put(station.id(), station));
            return true;
        }

        @Override
        public boolean remove(String id) {
            stations.remove(id);
            return true;
        }
    }

    static final class Claims implements StationClaims {
        private final Map<String, String> made = new HashMap<>();
        final Map<String, Station> kept = new HashMap<>();
        boolean working = true;
        private boolean refuses;
        Predicate<Station> trusts = station -> true;

        @Override
        public boolean working() {
            return working;
        }

        @Override
        public Optional<String> create(String name, String world, int x, int z) {
            if (refuses) {
                return Optional.empty();
            }
            String id = UUID.randomUUID().toString();
            made.put(id, name + "@" + (double) x);
            return Optional.of(id);
        }

        @Override
        public Optional<String> find(String name, String world, int x, int z) {
            return made.entrySet().stream()
                    .filter(claim -> claim.getValue().equals(name + "@" + (double) x))
                    .map(Map.Entry::getKey)
                    .findFirst();
        }

        @Override
        public boolean keep(Station station) {
            if (!trusts.test(station)) {
                return false;
            }
            kept.put(station.claim(), station);
            return true;
        }

        @Override
        public boolean release(String claimId) {
            made.remove(claimId);
            return true;
        }
    }

    static final class Deck implements StationDeck {
        private final List<Spot> placed = new ArrayList<>();
        private final List<Spot> removed = new ArrayList<>();
        private boolean places = true;
        /** What the next builds find, before {@code places} decides. */
        private final List<Outcome> found = new ArrayList<>();

        @Override
        public CompletableFuture<Outcome> place(Spot middle) {
            Outcome outcome = !found.isEmpty() ? found.remove(0) : places ? Outcome.PLACED : Outcome.UNKNOWN;
            if (outcome == Outcome.PLACED) {
                placed.add(middle);
            }
            return CompletableFuture.completedFuture(outcome);
        }

        @Override
        public CompletableFuture<Void> remove(Spot middle) {
            placed.remove(middle);
            removed.add(middle);
            return CompletableFuture.completedFuture(null);
        }
    }

    static final class Wallet implements Purse {
        final Map<PlayerId, Integer> iron = new HashMap<>();
        final Map<PlayerId, Integer> copper = new HashMap<>();
        private boolean takes = true;
        private CompletableFuture<Boolean> later;

        @Override
        public CompletableFuture<Boolean> has(PlayerId player, int ironBars, int copperBars) {
            return CompletableFuture.completedFuture(carries(player, ironBars, copperBars));
        }

        private boolean carries(PlayerId player, int ironBars, int copperBars) {
            return iron.getOrDefault(player, 0) >= ironBars && copper.getOrDefault(player, 0) >= copperBars;
        }

        @Override
        public CompletableFuture<Boolean> take(PlayerId player, int ironBars, int copperBars) {
            if (later != null) {
                return later;
            }
            if (!takes || !carries(player, ironBars, copperBars)) {
                return CompletableFuture.completedFuture(false);
            }
            iron.merge(player, -ironBars, Integer::sum);
            copper.merge(player, -copperBars, Integer::sum);
            return CompletableFuture.completedFuture(true);
        }
    }

    @Test
    void aMakingStationWithAClaimStaysInTheStoreWithoutClaims() {
        Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(SPACE), List.of()));
        PlaceWorlds worlds = new PlaceWorlds(
                places, sheet -> CompletableFuture.completedFuture(null), new RecordingLog(), new FakeClock());
        SpaceAreas areas = new SpaceAreas(places, movers(), (world, space) -> grid, null, null);
        StationStore store = new Store();
        Stations stations = new Stations(
                store,
                deck,
                wallet,
                places,
                worlds,
                (player, permission) -> true,
                log,
                events,
                areas,
                new Rooms(places, new FakeClock(), Runnable::run));
        stations.use(player -> fighting, settings, null);

        Station station = new Station(
                "half", 0, "Home", ana, java.util.Set.of(), Station.State.MAKING, "claim-id", "multiversaltale:moon");
        store.save(station);
        stations.recover();

        assertThat(store.all()).containsExactly(station);
    }

    @Test
    void withoutClaimsAHalfMadeStationWithNoClaimIsKeptForTheNextStart() {
        Station station =
                new Station("half", 0, "Home", ana, Set.of(), Station.State.MAKING, "", "multiversaltale:moon");
        store.save(station);
        stations.use(player -> fighting, settings, null);

        stations.recover();

        assertThat(store.all()).containsExactly(station);
    }

    @Test
    void withoutClaimsNoStationIsBuiltRenamedOrPaidFor() {
        Station made = create(ana, "Home").value();
        int iron = wallet.iron.get(ana);
        stations.use(player -> fighting, settings, null);

        assertThat(create(bo, "Other").error().code()).endsWith("Claims");
        assertThat(stations.rename(ana, made.id(), "New").error().code()).endsWith("Claims");
        assertThat(store.all()).extracting(Station::name).containsExactly("Home");
        assertThat(wallet.iron.get(ana)).isEqualTo(iron);
    }
}
