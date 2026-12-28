package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.application.room.FakeBlocks;
import net.ofatech.multiversaltale.application.runtime.ModRuntime;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BaseResult;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakePlatform;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestModPlatforms;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The station command, travel, start and API, through the whole mod. */
class StationRuntimeTest {

    @TempDir
    Path folder;

    private final FakePlatform platform = new FakePlatform();
    private final StationsTest.Store store = new StationsTest.Store();
    private final StationsTest.Claims claims = new StationsTest.Claims();
    private final StationsTest.Deck deck = new StationsTest.Deck();
    private final StationsTest.Wallet wallet = new StationsTest.Wallet();
    private final List<Spot> moved = new ArrayList<>();
    private ModRuntime runtime;
    private final List<String> laidOut = new ArrayList<>();
    private Spot standing;

    private PlayerId start() {
        platform.stationStore = store;
        platform.spaceLayouts = (world, space) -> {
            laidOut.add(world);
            return new OneWorldLayouts(folder, new RecordingLog()).lay(world, space);
        };
        platform.stationDeck = deck;
        platform.purse = wallet;
        platform.sheets = () -> new PlaceCatalog(List.of(StationsTest.space()), List.of());
        platform.movers = new NoMovers() {
            @Override
            public Optional<Spot> feet(PlayerId player) {
                return standing == null ? super.feet(player) : Optional.of(standing);
            }

            @Override
            public CompletableFuture<Optional<Spot>> near(Spot spot) {
                return CompletableFuture.completedFuture(Optional.of(spot));
            }

            @Override
            public CompletableFuture<Void> move(PlayerId player, Spot to) {
                moved.add(to);
                return CompletableFuture.completedFuture(null);
            }
        };
        platform.mods.loaded.add("Test:Returns");
        platform.mods.loaded.add(TestModPlatforms.SETTINGS);
        platform.mods.loaded.add(TestModPlatforms.CLAIMS);
        TestModPlatforms.Claims.stationClaims = claims;
        TestModPlatforms.Claims.launchBaseClaims = new LaunchBaseClaims() {
            @Override
            public Optional<String> create(String name, String world, Collection<Cell> cells) {
                return Optional.of("claim-" + name);
            }

            @Override
            public Optional<String> find(String name, String world) {
                return Optional.empty();
            }

            @Override
            public boolean release(String claimId) {
                return true;
            }
        };
        runtime = new ModRuntime(platform, StationRuntimeTest.class.getClassLoader());
        runtime.setup();
        runtime.start();
        PlayerId ana = platform.players.join("Ana").id();
        wallet.iron.put(ana, 40);
        wallet.copper.put(ana, 20);
        return ana;
    }

    @AfterEach
    void stop() {
        runtime.shutdown();
        TestModPlatforms.Claims.stationClaims = null;
        TestModPlatforms.Claims.launchBaseClaims = null;
    }

    private String station(PlayerId player, String action) {
        return platform.commands
                .run("station", platform.players.find(player).orElseThrow(), Map.of("action", action))
                .value()
                .text()
                .orElse("");
    }

    @Test
    void pressurizedStationStillFloatsWithoutAGenerator() {
        PlayerId ana = start();
        station(ana, "create Home");
        String world = StationsTest.space().worldName();
        var machine = new Cell(1024, 121, 0);
        var air = new FakeBlocks();
        air.room(machine, new Cell(1027, 123, 3));
        var rooms = platform.airMakers.rules;
        rooms.load(world, machine, Optional.of(ana), SavedRoom.NEW, false);
        for (int i = 0; i < 240; i++) {
            platform.clock.now = platform.clock.now.plusMillis(50);
            rooms.tick(world, air);
        }
        var player = new FakeFloatingBody(ana);
        player.world = world;
        player.position = new Vec(1025.5, 122, 1.5);
        assertThat(MultiversalTaleApi.get().rooms().at(player.feet())).isEqualTo(RoomAir.FULL);
        platform.floating.take(player, 0.05);
        assertThat(player.moving).isNotNull();
    }

    @Test
    void aStationOwnerCanSwitchGravityOff() {
        PlayerId ana = start();
        station(ana, "create Home");
        String stationId = store.all().getFirst().id();
        var api = MultiversalTaleApi.get().stations();
        String world = StationsTest.space().worldName();
        var generator = new Spot(world, 1025, 121, 0);
        platform.gravity.place(generator);
        assertThat(api.switchGravity(ana, generator, true).join().isSuccess()).isTrue();
        assertThat(api.gravityGenerators(stationId).get(generator).name()).isEqualTo("RUNNING"); // really on
        assertThat(api.switchGravity(ana, generator, false).join().isSuccess()).isTrue();
        assertThat(api.gravityGenerators(stationId).get(generator).name()).isEqualTo("OFF"); // really off
    }

    @Test
    void aPlacedGeneratorGivesWeightInADryRoomAndItsBreakLeavesStandingPlayersOnTheFloor() {
        PlayerId ana = start();
        station(ana, "create Home");
        var api = MultiversalTaleApi.get().stations();
        String world = StationsTest.space().worldName();
        var generator = new Spot(world, 1025, 121, 0);
        var feet = new Spot(world, 1024.5, 121, 0.5);
        var land = new FakeBlocks();
        land.room(new Cell(1024, 121, 0), new Cell(1025, 122, 1));
        var rooms = platform.airMakers.rules;
        platform.gravity.place(generator);
        assertThat(api.hasGeneratorWeight(feet)).isFalse();
        assertThat(api.switchGravity(ana, generator, true).join().isSuccess()).isTrue();
        var player = new FakeFloatingBody(ana);
        player.world = world;
        player.position = new Vec(feet.x(), feet.y(), feet.z());
        platform.floating.take(player, 0.05);
        rooms.tick(world, land);
        assertThat(api.hasGeneratorWeight(feet)).isTrue();
        assertThat(api.hasGeneratorWeight(new Spot(world, 1028, 121, 0))).isFalse();
        platform.floating.take(player, 0.05);
        assertThat(player.brakes).isEqualTo(1);
        player.standing = true;
        player.canFloat = false;
        platform.gravity.rules.worldClosed(world);
        rooms.closed(world);
        assertThat(api.hasGeneratorWeight(feet)).isFalse();
        platform.gravity.load(generator);
        rooms.tick(world, land);
        assertThat(api.hasGeneratorWeight(feet)).isTrue();
        platform.gravity.breakBlock(generator);
        platform.floating.take(player, 0.05);
        assertThat(api.hasGeneratorWeight(feet)).isFalse();
        assertThat(player.moving).isNull();
        player.standing = false;
        player.canFloat = true;
        platform.floating.take(player, 0.05);
        assertThat(player.moving).isNotNull();
    }

    @Test
    void theCommandBuildsTravelsToAndRenamesAStation() {
        PlayerId ana = start();

        station(ana, "create Home");
        Station made = store.all().getFirst();
        assertThat(made.name()).isEqualTo("Home");
        assertThat(MultiversalTaleApi.get().stations().list()).containsExactly(made);

        station(ana, "go");
        assertThat(moved).containsExactly(new Spot(StationsTest.space().worldName(), 1024.5, 121, 0.5));

        station(ana, "rename Far Away");
        assertThat(store.all().getFirst().name()).isEqualTo("Far Away");
        station(ana, "close");
        assertThat(store.all().getFirst().state()).isEqualTo(Station.State.OPEN);
        station(ana, "close confirm");
        assertThat(store.all().getFirst().state()).isEqualTo(Station.State.CLOSED);
    }

    @Test
    void theStationsModuleAddsNamesToThePlacesCommandPage() {
        List<PlacesView> opened = new ArrayList<>();
        platform.placesDisplay = (player, screen) -> opened.add(screen.view());
        PlayerId ana = start();
        station(ana, "create Home");

        var sender = platform.players.find(ana).orElseThrow();
        assertThat(platform.commands.run("places", sender, Map.of()).isSuccess())
                .isTrue();
        assertThat(opened)
                .singleElement()
                .satisfies(view -> assertThat(view.stations())
                        .hasValueSatisfying(
                                stations -> assertThat(stations.names()).containsExactly("Home")));
    }

    @Test
    void whoHasNoStationIsToldWhatOneCostsInTheCommand() {
        PlayerId ana = start();

        String text = station(ana, "");

        assertThat(text).isEqualTo("multiversaltale.station.none multiversaltale.station.cost");
    }

    @Test
    void apiOfReturnsTheStationsThePlayerOwns() {
        PlayerId ana = start();
        station(ana, "create Home");
        PlayerId bo = platform.players.join("Bo").id();

        var api = MultiversalTaleApi.get().stations();
        assertThat(api.of(ana)).containsExactly(store.all().getFirst());
        assertThat(api.of(bo)).isEmpty();
    }

    @Test
    void apiAtReturnsTheStationAtASpot() {
        PlayerId ana = start();
        station(ana, "create Home");
        String world = StationsTest.space().worldName();
        var api = MultiversalTaleApi.get().stations();

        assertThat(api.at(new Spot(world, 1024, 64, 0))).contains(store.all().getFirst());
        assertThat(api.at(new Spot("default", 1024, 64, 0))).isEmpty();
        assertThat(api.at(new Spot(world, 5000, 64, 5000))).isEmpty();
    }

    @Test
    void theCommandInvitesRemovesHandsOverAndLetsAMemberLeave() {
        PlayerId ana = start();
        PlayerId bo = platform.players.join("Bo").id();
        station(ana, "create Home");

        station(ana, "invite bo");
        assertThat(store.all().getFirst().members()).containsExactly(bo);
        station(ana, "remove Bo");
        assertThat(store.all().getFirst().members()).isEmpty();

        station(ana, "invite Bo");
        station(bo, "leave Home");
        assertThat(store.all().getFirst().members()).isEmpty();

        station(ana, "invite Bo");
        station(ana, "handover Bo");
        assertThat(store.all().getFirst().owner()).isEqualTo(ana);
        station(ana, "handover Bo confirm");
        assertThat(store.all().getFirst().owner()).isEqualTo(bo);
    }

    @Test
    void aPlayerAlreadyInOpenSpaceIsToldToFlyThere() {
        PlayerId ana = start();
        station(ana, "create Home");
        standing = new Spot(StationsTest.space().worldName(), 0, 100, 0);

        station(ana, "go");

        assertThat(moved).isEmpty();
        assertThat(platform.messenger.textsTo(ana)).contains("multiversaltale.travel.already_in_space");
    }

    @Test
    void whatTheClaimRefusesToFollowIsSaidPlainlyAndTriedAgainByTheTask() {
        PlayerId ana = start();
        PlayerId bo = platform.players.join("Bo").id();
        station(ana, "create Home");
        station(ana, "invite Bo");

        claims.trusts = StationsTest.refusingOnce();
        assertThat(station(ana, "remove Bo")).isEqualTo("multiversaltale.station.removed_behind");
        assertThat(claims.kept.values())
                .allSatisfy(claim -> assertThat(claim.members()).containsExactly(bo));
        platform.scheduler.runAll();
        assertThat(claims.kept.values())
                .allSatisfy(claim -> assertThat(claim.members()).isEmpty());

        claims.trusts = StationsTest.refusingOnce();
        assertThat(station(ana, "rename Far")).isEqualTo("multiversaltale.station.renamed_behind");

        claims.trusts = StationsTest.refusingOnce();
        assertThat(station(ana, "close confirm")).isEqualTo("multiversaltale.station.closed_behind");
    }

    @Test
    void aMemberWhoLeavesAndTheOwnerAreBothToldTheLandStillLetsThemBuild() {
        PlayerId ana = start();
        PlayerId bo = platform.players.join("Bo").id();
        station(ana, "create Home");
        station(ana, "invite Bo");
        claims.trusts = StationsTest.refusingOnce();

        assertThat(station(bo, "leave Home")).isEqualTo("multiversaltale.station.left_behind");
        assertThat(platform.messenger.textsTo(ana)).contains("multiversaltale.station.left_owner_behind");
    }

    @Test
    void theServerStartingRemovesWhatACrashLeftHalfMade() {
        PlayerId ana = start();
        store.save(new Station(
                "half", 0, "Home", ana, java.util.Set.of(), Station.State.MAKING, "", "multiversaltale:moon"));

        platform.connectedPublisher.publish(new ServerStarted());

        assertThat(store.all()).isEmpty();
    }

    @Test
    void openSpaceIsLaidOutWhenTheServerStarts() {
        start();

        platform.connectedPublisher.publish(new ServerStarted());

        assertThat(laidOut).containsExactly(StationsTest.space().worldName());
    }

    @Test
    void worldsApiAtOpenSpaceThroughTheApi() {
        PlayerId ana = start();
        assertThat(MultiversalTaleApi.get().places().reload(ana).isSuccess()).isTrue();
        assertThat(MultiversalTaleApi.get()
                        .worlds()
                        .at(StationsTest.space().worldName())
                        .place())
                .hasValue(StationsTest.space().id());
    }

    @Test
    void spaceApiStateThroughTheApi() {
        PlayerId ana = start();
        FakeFloatingBody body = new FakeFloatingBody(ana);
        body.world = StationsTest.space().worldName();
        platform.floating.take(body, 0.05);
        assertThat(MultiversalTaleApi.get().space().state(ana).speed()).isPresent();
    }

    @Test
    void launchBasePlaceWhileNotStandingThroughTheApi() {
        PlayerId ana = start();
        assertThat(MultiversalTaleApi.get().launchBases().place(ana).join().end())
                .isEqualTo(BaseResult.End.NOT_ONLINE);
    }
}
