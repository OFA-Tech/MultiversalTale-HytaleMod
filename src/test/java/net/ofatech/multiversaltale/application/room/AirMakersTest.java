package net.ofatech.multiversaltale.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomState;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.result.Result;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerData;
import net.ofatech.multiversaltale.fakes.FakeWorldIds;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Who may place, switch and break an Air Maker. */
class AirMakersTest {

    private static final String MOON = TestPlaces.MOON;
    private static final Cell MACHINE = new Cell(10, 99, 10);
    private static final Cell HOLE = new Cell(12, 100, 10);
    private static final PlayerId OWNER = PlayerId.of(new UUID(0, 1));
    private static final PlayerId STRANGER = PlayerId.of(new UUID(0, 2));
    private static final PlayerId ADMIN = PlayerId.of(new UUID(0, 3));

    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeBlocks blocks = new FakeBlocks();
    private final FakePlayerData data = new FakePlayerData();
    private final RecordingLog log = new RecordingLog();
    private final Set<PlayerId> admins = new HashSet<>(Set.of(ADMIN));
    private final Rooms rooms = new Rooms(TestPlaces.all(), clock, Runnable::run);
    private final FakeWorldIds worlds = new FakeWorldIds();
    private final Set<String> ownWorlds = new HashSet<>();
    private AirMakers makers = makers();

    @BeforeEach
    void start() {
        rooms.start(settings, log);
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11));
    }

    @Test
    void onlyTheOwnerAndAdminsSwitchIt() {
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        seconds(12);

        assertRefused(makers.switchTo(STRANGER, MOON, MACHINE, false), "Room.NotYours");
        assertThat(state()).isEqualTo(RoomState.FULL);

        assertThat(makers.switchTo(OWNER, MOON, MACHINE, false).isSuccess()).isTrue();
        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(makers.switchTo(ADMIN, MOON, MACHINE, true).isSuccess()).isTrue();
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void rightsAreAskedAgainEveryTime() {
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        assertThat(makers.switchTo(ADMIN, MOON, MACHINE, false).isSuccess()).isTrue();

        admins.clear();

        assertRefused(makers.switchTo(ADMIN, MOON, MACHINE, true), "Room.NotYours");
    }

    @Test
    void switchingWhereNoMachineIsSaysSo() {
        assertRefused(makers.switchTo(ADMIN, MOON, MACHINE, true), "Room.NoMachine");
    }

    @Test
    void aStrangerBreaksItOnlyWhileItGivesNobodyAir() {
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        assertStrangerRefusedWhile(RoomState.SEARCHING);
        seconds(5);
        assertStrangerRefusedWhile(RoomState.FILLING);
        seconds(10);
        assertStrangerRefusedWhile(RoomState.FULL);

        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(3);
        assertStrangerRefusedWhile(RoomState.LEAKING);
        seconds(12);
        assertStrangerAllowedWhile(RoomState.OPEN);
    }

    @Test
    void aSwitchedOffMachineIsKeptUntilItsAirIsGone() {
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        seconds(12);
        makers.switchTo(OWNER, MOON, MACHINE, false);

        seconds(290);
        assertStrangerRefusedWhile(RoomState.SWITCHED_OFF);
        seconds(20);
        assertStrangerAllowedWhile(RoomState.SWITCHED_OFF);
    }

    @Test
    void aStrangerBreaksOneThatIsTooBigOrNotNeeded() {
        settings.roomSize = 20;
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        seconds(3);
        assertStrangerAllowedWhile(RoomState.TOO_BIG);

        makers.placed(TestPlaces.GREEN, MACHINE, Optional.of(OWNER), false);
        assertThat(makers.mayBreak(TestPlaces.GREEN, MACHINE, Optional.of(STRANGER))
                        .isSuccess())
                .isTrue();
    }

    @Test
    void aStrangerNeverBreaksOneWhoseRoomIsNotLoaded() {
        blocks.set(HOLE, BlockShape.EMPTY);
        blocks.notLoaded.add(new Cell(32, 100, 10).area());
        blocks.fill(new Cell(12, 102, 9), new Cell(40, 102, 11), BlockShape.FULL);
        blocks.fill(new Cell(12, 99, 9), new Cell(40, 99, 11), BlockShape.FULL);
        blocks.fill(new Cell(12, 100, 9), new Cell(40, 101, 9), BlockShape.FULL);
        blocks.fill(new Cell(12, 100, 11), new Cell(40, 101, 11), BlockShape.FULL);
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        seconds(3);

        assertStrangerRefusedWhile(RoomState.NOT_LOADED);
    }

    @Test
    void theOwnerAndAdminsAlwaysBreakItAndAnExplosionNever() {
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        seconds(12);

        assertThat(makers.mayBreak(MOON, MACHINE, Optional.of(OWNER)).isSuccess())
                .isTrue();
        assertThat(makers.mayBreak(MOON, MACHINE, Optional.of(ADMIN)).isSuccess())
                .isTrue();
        assertThat(makers.mayBreak(MOON, MACHINE, Optional.empty()).isFailure()).isTrue();

        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(20);
        assertThat(state()).isEqualTo(RoomState.OPEN);
        assertThat(makers.mayBreak(MOON, MACHINE, Optional.empty()).isFailure()).isTrue();
    }

    @Test
    void otherBlocksAreNotOurBusiness() {
        assertThat(makers.mayBreak(MOON, HOLE, Optional.of(STRANGER)).isSuccess())
                .isTrue();
        assertThat(makers.mayBreak(MOON, HOLE, Optional.empty()).isSuccess()).isTrue();
    }

    @Test
    void theEleventhMachineIsRefusedAlsoAfterARestart() {
        for (int i = 0; i < 10; i++) {
            assertThat(makers.mayPlace(OWNER).isSuccess()).isTrue();
            makers.placed(i < 5 ? MOON : TestPlaces.FOG, new Cell(i, 0, 0), Optional.of(OWNER), false);
        }
        assertRefused(makers.mayPlace(OWNER), "Room.TooMany");
        assertThat(makers.mayPlace(STRANGER).isSuccess()).isTrue();

        makers = makers();

        assertRefused(makers.mayPlace(OWNER), "Room.TooMany");
    }

    @Test
    void loadingAndUnloadingDoNotCountAndBreakingGivesOneBack() {
        for (int i = 0; i < 10; i++) {
            makers.placed(MOON, new Cell(i, 0, 0), Optional.of(OWNER), false);
        }
        makers.unload(MOON, new Cell(3, 0, 0));
        assertRefused(makers.mayPlace(OWNER), "Room.TooMany");
        makers.load(MOON, new Cell(3, 0, 0), Optional.of(OWNER), SavedRoom.NEW, false);

        makers.broken(MOON, new Cell(3, 0, 0));

        assertThat(makers.mayPlace(OWNER).isSuccess()).isTrue();
        makers.placed(MOON, new Cell(3, 0, 0), Optional.of(OWNER), false);
        assertRefused(makers.mayPlace(OWNER), "Room.TooMany");
    }

    @Test
    void machinesInADeletedWorldDoNotCountButThoseInAClosedOneDo() {
        ownWorlds.add(TestPlaces.FOG);
        tenIn(TestPlaces.FOG);
        makers.closed(TestPlaces.FOG);
        assertRefused(makers.mayPlace(OWNER), "Room.TooMany");

        worlds.deleted.add(TestPlaces.FOG);

        assertThat(makers.mayPlace(OWNER).isSuccess()).isTrue();
    }

    @Test
    void machinesOfAWorldThatWasMadeAgainDoNotCountAndNewOnesDo() {
        tenIn(TestPlaces.FOG);
        makers.closed(TestPlaces.FOG);

        worlds.ids.put(TestPlaces.FOG, "second");

        assertThat(makers.mayPlace(OWNER).isSuccess()).isTrue();
        tenIn(TestPlaces.FOG);
        assertRefused(makers.mayPlace(OWNER), "Room.TooMany");
        makers.broken(TestPlaces.FOG, new Cell(3, 0, 0));
        assertThat(makers.mayPlace(OWNER).isSuccess()).isTrue();
    }

    @Test
    void machinesInAPlaceWithoutItsSheetDoNotCountAndThoseInOrdinaryWorldsDo() {
        tenIn("my old world");
        assertRefused(makers.mayPlace(OWNER), "Room.TooMany");

        ownWorlds.add("my old world");

        assertThat(makers.mayPlace(OWNER).isSuccess()).isTrue();
    }

    @Test
    void damagedLinesAreSkippedAndLoggedAndTheOthersStillCount() {
        data.put(OWNER, "air_makers", "1 2 3 " + MOON + "\nbroken");

        assertThat(makers.mayPlace(OWNER).isSuccess()).isTrue();
        assertThat(log.contains("1 2 3 " + MOON)).isTrue();
        assertThat(log.contains("broken")).isTrue();

        tenIn(MOON);
        assertRefused(makers.mayPlace(OWNER), "Room.TooMany");
    }

    @Test
    void aClosedWorldIsForgottenAndTheOthersAreNot() {
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        makers.placed(TestPlaces.FOG, MACHINE, Optional.of(OWNER), false);

        makers.closed(MOON);

        assertThat(makers.mayUse(OWNER, MOON, MACHINE)).isFalse();
        assertThat(rooms.status(MOON, MACHINE)).isEmpty();
        assertThat(makers.mayUse(OWNER, TestPlaces.FOG, MACHINE)).isTrue();
        assertThat(rooms.status(TestPlaces.FOG, MACHINE)).isPresent();
    }

    @Test
    void aMachineNobodyPlacedBelongsToAdmins() {
        makers.placed(MOON, MACHINE, Optional.empty(), false);
        seconds(12);

        assertRefused(makers.switchTo(STRANGER, MOON, MACHINE, false), "Room.NotYours");
        assertThat(makers.switchTo(ADMIN, MOON, MACHINE, false).isSuccess()).isTrue();
    }

    @Test
    void theOwnerIsKnownAgainAfterLoading() {
        makers.load(MOON, MACHINE, Optional.of(OWNER), SavedRoom.NEW, false);

        assertThat(makers.mayUse(OWNER, MOON, MACHINE)).isTrue();
        assertThat(makers.mayUse(STRANGER, MOON, MACHINE)).isFalse();
    }

    private void tenIn(String world) {
        for (int i = 0; i < 10; i++) {
            makers.placed(world, new Cell(i, 0, 0), Optional.of(OWNER), false);
        }
    }

    private AirMakers makers() {
        return new AirMakers(
                rooms,
                (who, node) -> admins.contains(who) && node.equals(AirMakers.ADMIN),
                data,
                TestPlaces.all(),
                ownWorlds::contains,
                worlds,
                log);
    }

    private RoomState state() {
        return rooms.status(MOON, MACHINE).orElseThrow().state();
    }

    private void assertStrangerRefusedWhile(RoomState state) {
        assertThat(state()).isEqualTo(state);
        assertRefused(makers.mayBreak(MOON, MACHINE, Optional.of(STRANGER)), "Room.GivesAir");
    }

    private void assertStrangerAllowedWhile(RoomState state) {
        assertThat(state()).isEqualTo(state);
        assertThat(makers.mayBreak(MOON, MACHINE, Optional.of(STRANGER)).isSuccess())
                .isTrue();
    }

    private static void assertRefused(Result<Void> result, String code) {
        assertThat(result.isFailure()).isTrue();
        assertThat(result.error().code()).isEqualTo(code);
    }

    private void seconds(int seconds) {
        for (int tick = 0; tick < seconds * 20; tick++) {
            clock.now = clock.now.plusMillis(50);
            rooms.tick(MOON, blocks);
        }
    }
}
