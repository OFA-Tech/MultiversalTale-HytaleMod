package net.ofatech.multiversaltale.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Box;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.model.room.RoomChange;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.domain.model.room.RoomState;
import net.ofatech.multiversaltale.domain.model.room.RoomStatus;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.room.Side;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RoomsTest {

    private static final String MOON = TestPlaces.MOON;
    private static final Cell MACHINE = new Cell(10, 99, 10);
    private static final Cell SECOND = new Cell(9, 99, 9);
    private static final Cell HOLE = new Cell(12, 100, 10);
    private static final Spot INSIDE = new Spot(MOON, 11.5, 100.5, 11.5);
    private static final BlockShape DOOR = BlockShape.of(List.of(new Box(0.4, 0, 0, 0.6, 1, 1)));
    private static final BlockShape DOOR_OPEN = BlockShape.of(List.of(new Box(0.5, 0, 0, 1, 1, 0.1)));
    private static final PlayerId PLAYER = PlayerId.of(new UUID(0, 1));

    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeBlocks blocks = new FakeBlocks();
    private final RecordingLog log = new RecordingLog();
    private final List<RoomChange> changes = new ArrayList<>();
    private final Rooms rooms = new Rooms(TestPlaces.all(), clock, Runnable::run);
    private final Others others = new Others();
    private final Set<Integer> built = new HashSet<>();

    @BeforeEach
    void start() {
        rooms.start(settings, log);
        rooms.askOthers(others);
        rooms.onChange(changes::add);
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11));
    }

    @Test
    void aStationKeepsItsRoomWhileUnpoweredAndOccupied() {
        boolean[] running = {true};
        rooms.stationCoverage(spot -> running[0] ? "station" : null, spot -> "station");
        rooms.stationFeet(PLAYER, INSIDE);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);
        running[0] = false;
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);
        rooms.playerLeft(PLAYER);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).isEmpty();
    }

    @Test
    void theThirtyThirdRoomEvictsTheLeastRecentlyUsedRoom() {
        rooms.stationCoverage(spot -> "station");
        for (int i = 0; i < 33; i++) {
            Cell cell = new Cell(2 + 5 * (i % 6), 120, 2 + 5 * (i / 6));
            blocks.room(cell, cell);
        }
        for (int i = 0; i < 33; i++) {
            Spot foot = new Spot(MOON, 2.5 + 5 * (i % 6), 120, 2.5 + 5 * (i / 6));
            rooms.stationFeet(PLAYER, foot);
            rooms.tick(MOON, blocks);
            assertThat(rooms.closedSpace(foot, "station")).contains(AirSearch.End.CLOSED);
            if (i == 31) {
                assertThat(rooms.closedSpace(new Spot(MOON, 2.5, 120, 2.5), "station"))
                        .contains(AirSearch.End.CLOSED);
            }
        }
        assertThat(rooms.closedSpace(new Spot(MOON, 2.5, 120, 2.5), "station")).contains(AirSearch.End.CLOSED);
        assertThat(rooms.closedSpace(new Spot(MOON, 7.5, 120, 2.5), "station")).isEmpty();
    }

    @Test
    void openingAnInteriorDoorKeepsWeightOnEachSide() {
        rooms.stationCoverage(spot -> "station");
        var left = new Spot(MOON, 20.5, 110.5, 20.5);
        var right = new Spot(MOON, 24.5, 110.5, 20.5);
        var other = PlayerId.of(new UUID(0, 10));
        blocks.room(new Cell(20, 110, 20), new Cell(21, 110, 20));
        blocks.room(new Cell(23, 110, 20), new Cell(24, 110, 20));
        rooms.stationFeet(PLAYER, left);
        rooms.stationFeet(other, right);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(left, "station")).contains(AirSearch.End.CLOSED);
        assertThat(rooms.closedSpace(right, "station")).contains(AirSearch.End.CLOSED);
        blocks.set(new Cell(22, 110, 20), DOOR_OPEN);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(left, "station")).contains(AirSearch.End.CLOSED);
        assertThat(rooms.closedSpace(right, "station")).contains(AirSearch.End.CLOSED);
    }

    @Test
    void dryClosedRoomIsSharedAndTheOutsideDoorInvalidatesIt() {
        rooms.stationCoverage(spot -> "station");
        rooms.stationFeet(PLAYER, INSIDE);
        assertThat(rooms.closedSpace(INSIDE, "station")).isEmpty();
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);
        int read = blocks.shapesRead;
        Spot across = new Spot(MOON, 9.5, 100.5, 9.5);
        for (int i = 0; i < 30; i++) {
            rooms.stationFeet(PlayerId.of(new UUID(1, i)), across);
        }
        rooms.tick(MOON, blocks);
        assertThat(blocks.shapesRead).isEqualTo(read);
        assertThat(rooms.closedSpace(across, "station")).contains(AirSearch.End.CLOSED);
        var cold = new Rooms(TestPlaces.all(), clock, Runnable::run);
        cold.start(settings, log);
        cold.stationCoverage(spot -> "station");
        for (int i = 0; i < 30; i++) {
            cold.stationFeet(PlayerId.of(new UUID(1, i)), i % 2 == 0 ? across : INSIDE);
        }
        cold.tick(MOON, blocks);
        assertThat(cold.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);
        assertThat(cold.closedSpace(across, "station")).contains(AirSearch.End.CLOSED);
        assertThat(blocks.shapesRead - read).isEqualTo(read);
        blocks.set(HOLE, BlockShape.EMPTY);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.OPEN);
        blocks.set(HOLE, DOOR);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);
        rooms.closed(MOON);
        assertThat(rooms.closedSpace(INSIDE, "station")).isEmpty();
    }

    @Test
    void walkingThroughOneRoomStartsOneSearch() {
        rooms.stationCoverage(spot -> "station");
        rooms.stationFeet(PLAYER, INSIDE);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);

        // Walk through the same room: no new search, same answer kept, no extra block reads.
        int firstReads = blocks.shapesRead;
        rooms.stationFeet(PLAYER, new Spot(MOON, 10.5, 100.5, 10.5));
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(new Spot(MOON, 10.5, 100.5, 10.5), "station"))
                .contains(AirSearch.End.CLOSED);
        assertThat(blocks.shapesRead - firstReads).isZero();

        rooms.stationFeet(PLAYER, new Spot(MOON, 11.5, 100.5, 11.5));
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(new Spot(MOON, 11.5, 100.5, 11.5), "station"))
                .contains(AirSearch.End.CLOSED);
        assertThat(blocks.shapesRead - firstReads).isZero();

        // A new cell outside the kept room starts a search.
        rooms.stationFeet(PLAYER, new Spot(MOON, 20.5, 100.5, 20.5));
        rooms.tick(MOON, blocks);
        assertThat(blocks.shapesRead - firstReads).isGreaterThan(0);
    }

    @Test
    void stationCloseDropsKeptSpaces() {
        rooms.stationCoverage(spot -> "station");
        rooms.stationFeet(PLAYER, INSIDE);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);

        rooms.closed(MOON);
        assertThat(rooms.closedSpace(INSIDE, "station")).isEmpty();
    }

    @Test
    void worldUnloadDropsKeptSpaces() {
        rooms.stationCoverage(spot -> "station");
        rooms.stationFeet(PLAYER, INSIDE);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);

        rooms.playerLeft(PLAYER);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).isEmpty();
    }

    @Test
    void airMakersGetTheWholeSliceBeforeGravity() {
        settings.roomSpeed = 1;
        rooms.stationCoverage(spot -> "station");
        rooms.stationFeet(PLAYER, INSIDE);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).isEmpty();
        seconds(12);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);
    }

    @Test
    void uncoveredEmptyAndUnloadedSpacesNeverGrantWeight() {
        Spot deck = new Spot(MOON, 32.5, 100.5, 10.5);
        rooms.stationCoverage(spot -> "station");
        rooms.stationFeet(PLAYER, deck);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(deck, "station")).contains(AirSearch.End.OPEN);
        rooms.stationFeet(PLAYER, INSIDE);
        blocks.notLoaded.add(Rooms.cell(INSIDE).area());
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(deck, "station")).isEmpty();
        assertThat(rooms.closedSpace(INSIDE, "station")).isEmpty();
        blocks.notLoaded.clear();
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.CLOSED);
        rooms.playerLeft(PLAYER);
        rooms.tick(MOON, blocks);
        assertThat(rooms.closedSpace(INSIDE, "station")).isEmpty();
    }

    @Test
    void sizeAndReachLimitsApplyToGravity() {
        rooms.stationCoverage(spot -> "station");
        rooms.stationFeet(PLAYER, INSIDE);
        blocks.room(new Cell(0, 96, 0), new Cell(16, 111, 16));
        seconds(1);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.TOO_BIG);
        blocks.room(new Cell(0, 96, 0), new Cell(16, 111, 16));
        settings.roomSize = 8192;
        settings.roomReach = 8;
        seconds(1);
        assertThat(rooms.closedSpace(INSIDE, "station")).contains(AirSearch.End.TOO_BIG);
    }

    @Test
    void aClosedRoomFillsInTenSeconds() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        assertThat(state()).isEqualTo(RoomState.SEARCHING);

        seconds(9);
        assertThat(status())
                .isEqualTo(new RoomStatus(RoomState.FILLING, 2, 27, 4096, 64, List.of(), false, true, false));
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);

        seconds(2);
        assertThat(status()).isEqualTo(new RoomStatus(RoomState.FULL, 0, 27, 4096, 64, List.of(), false, true, false));
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(rooms.around(new Spot(MOON, 13.5, 100.5, 10.5))).isEqualTo(RoomAir.NONE);
        assertThat(rooms.around(new Spot(TestPlaces.FOG, 11.5, 100.5, 11.5))).isEqualTo(RoomAir.NONE);
    }

    @Test
    void aRoomWithAHoleNeverFillsAndShowsTheWay() {
        blocks.set(HOLE, BlockShape.EMPTY);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);

        seconds(30);

        assertThat(state()).isEqualTo(RoomState.OPEN);
        assertThat(status().way()).contains(HOLE);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void aRoomAboveTheLimitSaysSoAndFillsOnceTheAdminRaisesIt() {
        settings.roomSize = 20;
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.TOO_BIG);

        settings.roomSize = 27;
        seconds(20);
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void aHoleLeavesTenSecondsOfAirEverywhereInTheRoom() {
        full();

        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(2);
        assertThat(state()).isEqualTo(RoomState.LEAKING);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(rooms.ending(INSIDE)).hasValueSatisfying(end -> {
            assertThat(end.open()).isTrue();
            assertThat(end.secondsLeft()).isBetween(8, 10);
        });

        seconds(6);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        seconds(4);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        assertThat(rooms.ending(INSIDE)).isEmpty();
        assertThat(state()).isEqualTo(RoomState.OPEN);
    }

    @Test
    void afterTheAirIsGoneTheRoomHasToFillAgain() {
        full();
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(20);

        blocks.set(HOLE, BlockShape.FULL);
        seconds(7);

        assertThat(state()).isEqualTo(RoomState.FILLING);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        seconds(10);
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void aHoleClosedAfterSixSecondsLosesNothing() {
        full();
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(6);

        blocks.set(HOLE, BlockShape.FULL);

        for (int second = 0; second < 20; second++) {
            seconds(1);
            assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        }
        assertThat(state()).isEqualTo(RoomState.FULL);
        assertThat(rooms.ending(INSIDE)).isEmpty();
    }

    @Test
    void aHoleClosedInTheLastMomentWaitsForTheSearchHoweverSlow() {
        full();
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(2);
        ticksUntilSecondsLeft(1);
        assertThat(state()).isEqualTo(RoomState.LEAKING);
        settings.roomSpeed = 1;
        blocks.set(HOLE, BlockShape.FULL);

        for (int tick = 0; tick < 200; tick++) {
            tick();
            assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        }
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void changesAfterTheTenSecondsDoNotHoldALeakingRoomOpen() {
        full();
        blocks.set(HOLE, BlockShape.EMPTY);

        for (int tick = 0; tick < 13 * 20; tick++) {
            blocks.set(new Cell(5, 100, 5), BlockShape.EMPTY);
            tick();
        }

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void switchedOffItKeepsItsAirForFiveMinutes() {
        full();
        rooms.switchTo(MOON, MACHINE, false);
        seconds(2);
        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(secondsLeft()).isBetween(297, 298);

        seconds(295);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(rooms.ending(INSIDE)).contains(new RoomEnd(false, 3));
        seconds(5);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(secondsLeft()).isZero();
    }

    @Test
    void switchedOnAgainInTimeItLosesNothingAndLaterItFillsAgain() {
        full();
        rooms.switchTo(MOON, MACHINE, false);
        seconds(290);
        rooms.switchTo(MOON, MACHINE, true);
        seconds(20);
        assertThat(state()).isEqualTo(RoomState.FULL);

        rooms.switchTo(MOON, MACHINE, false);
        seconds(301);
        rooms.switchTo(MOON, MACHINE, true);
        seconds(3);
        assertThat(state()).isEqualTo(RoomState.FILLING);
    }

    @Test
    void switchedOffWhileFillingItGivesNothing() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        seconds(5);

        rooms.switchTo(MOON, MACHINE, false);
        seconds(20);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        assertThat(secondsLeft()).isZero();
    }

    @Test
    void aHoleInARoomThatIsSwitchedOffStillEmptiesItInTenSeconds() {
        full();
        rooms.switchTo(MOON, MACHINE, false);
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(5);
        assertThat(state()).isEqualTo(RoomState.LEAKING);

        blocks.set(HOLE, BlockShape.FULL);
        seconds(20);
        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(secondsLeft()).isBetween(273, 276);

        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(13);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void aBrokenMachineLeavesTenSecondsAndThenNothing() {
        full();

        rooms.broken(MOON, MACHINE);
        assertThat(rooms.status(MOON, MACHINE)).isEmpty();
        seconds(9);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(rooms.ending(INSIDE)).contains(new RoomEnd(false, 1));
        seconds(2);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        assertThat(changes.getLast().gone()).isTrue();
    }

    @Test
    void aNewMachineInThePlaceOfABrokenOneFillsTheRoomItself() {
        full();
        rooms.broken(MOON, MACHINE);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);

        seconds(9);
        assertThat(state()).isEqualTo(RoomState.FILLING);
        seconds(3);
        assertThat(state()).isEqualTo(RoomState.FULL);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"off", "broken", "unloaded"})
    void losingOneOfTwoMachinesChangesNothing(String loss) {
        rooms.load(MOON, SECOND, SavedRoom.NEW, false);
        full();

        lose(loss);

        for (int second = 0; second < 400; second++) {
            seconds(1);
            assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
            assertThat(rooms.ending(INSIDE)).isEmpty();
        }
    }

    /** The room reaches 2 blocks from the first machine and 3 from the second, and 2 is the limit. */
    @ParameterizedTest
    @ValueSource(strings = {"off", "broken", "unloaded"})
    void aSecondMachineWhoseLimitDoesNotCoverTheRoomSavesNobody(String loss) {
        blocks.room(new Cell(9, 99, 9), new Cell(12, 101, 11));
        settings.roomReach = 2;
        rooms.load(MOON, SECOND, SavedRoom.NEW, false);
        full();
        assertThat(rooms.status(MOON, SECOND).orElseThrow().state()).isEqualTo(RoomState.TOO_BIG);

        lose(loss);
        seconds(301);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    /** The second machine is in the wall, and a panel shuts it off from the first room. */
    @Test
    void aMachineBehindAPanelIsNotKeptByTheRoomBeforeIt() {
        blocks.room(new Cell(13, 99, 9), new Cell(15, 101, 11));
        blocks.set(new Cell(11, 100, 10), BlockShape.of(List.of(new Box(0.8, 0, 0, 1, 1, 1))));
        rooms.load(MOON, HOLE, SavedRoom.NEW, false);
        full();
        assertThat(rooms.status(MOON, HOLE).orElseThrow().state()).isEqualTo(RoomState.FULL);

        rooms.switchTo(MOON, HOLE, false);

        assertThat(rooms.status(MOON, HOLE).orElseThrow().kept()).isFalse();
    }

    @Test
    void constantChangesCostOneSearchASecond() {
        full();
        int oneSearch = readsFor(() -> {
            blocks.set(new Cell(5, 100, 5), BlockShape.EMPTY);
            seconds(2);
        });

        int reads = readsFor(() -> {
            for (int tick = 0; tick < 200; tick++) {
                blocks.set(new Cell(5, 100, 5), BlockShape.EMPTY);
                tick();
            }
        });

        assertThat(oneSearch).isPositive();
        assertThat(reads).isBetween(5 * oneSearch, 11 * oneSearch);
    }

    @Test
    void anOpenRoomWithoutAirIsSearchedEveryFiveSecondsAtMost() {
        blocks.set(HOLE, BlockShape.EMPTY);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        int oneSearch = readsFor(() -> seconds(4));

        int reads = readsFor(() -> {
            for (int tick = 0; tick < 400; tick++) {
                blocks.set(new Cell(5, 100, 5), BlockShape.EMPTY);
                tick();
            }
        });

        assertThat(oneSearch).isPositive();
        assertThat(reads).isBetween(2 * oneSearch, 5 * oneSearch);
    }

    @Test
    void aRoomWhereNothingChangesIsNotSearchedAgain() {
        full();

        assertThat(readsFor(() -> seconds(60))).isZero();
    }

    @Test
    void noTickSearchesMoreThanItMay() {
        settings.roomSpeed = 5;
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        rooms.load(MOON, SECOND, SavedRoom.NEW, false);

        for (int tick = 0; tick < 100; tick++) {
            assertThat(readsFor(this::tick)).isLessThanOrEqualTo(5 * 7 + 2);
        }
        assertThat(state()).isEqualTo(RoomState.FILLING);
    }

    /**
     * They all wait for the slow search of a fourth room, and queue in the opposite order. Each is in an area of its own,
     * so that a change in one does not queue another.
     */
    @Test
    void leakingRoomsGoFirstThenRoomsWithPlayers() {
        Cell empty = new Cell(50, 99, 10);
        Cell lived = new Cell(110, 99, 10);
        for (Cell machine : List.of(empty, lived)) {
            blocks.room(new Cell(machine.x() - 1, 99, 9), new Cell(machine.x() + 1, 101, 11));
            rooms.load(MOON, machine, SavedRoom.NEW, false);
        }
        full();
        rooms.playerAt(PLAYER, new Spot(MOON, 110.5, 100.5, 10.5));
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(2);
        assertThat(state()).isEqualTo(RoomState.LEAKING);
        settings.roomSpeed = 1;
        Cell slow = new Cell(72, 99, 10);
        blocks.room(new Cell(70, 99, 8), new Cell(74, 103, 12));
        rooms.load(MOON, slow, SavedRoom.NEW, false);
        tick();
        changes.clear();

        blocks.set(new Cell(empty.x() + 2, 100, 10), BlockShape.EMPTY);
        seconds(2);
        blocks.set(new Cell(lived.x() + 2, 100, 10), BlockShape.EMPTY);
        seconds(2);
        blocks.set(HOLE, BlockShape.FULL);
        assertThat(changes).isEmpty();
        for (int tick = 0; tick < 2000 && changes.size() < 4; tick++) {
            tick();
        }

        assertThat(changes).extracting(RoomChange::machine).containsExactly(slow, MACHINE, lived, empty);
    }

    @Test
    void aLeakingRoomIsSearchedOnceASecondAtMost() {
        full();
        blocks.set(HOLE, BlockShape.EMPTY);
        int oneSearch = readsFor(() -> seconds(2));
        assertThat(state()).isEqualTo(RoomState.LEAKING);

        int reads = readsFor(() -> {
            for (int tick = 0; tick < 100; tick++) {
                blocks.set(new Cell(5, 100, 5), BlockShape.EMPTY);
                tick();
            }
        });

        assertThat(oneSearch).isPositive();
        assertThat(reads).isBetween(3 * oneSearch, 6 * oneSearch);
    }

    @Test
    void aRoomLooksForChangesOnceASecond() {
        full();
        int before = blocks.countersRead;

        seconds(60);

        assertThat(blocks.countersRead - before).isBetween(59, 61);
    }

    /** The search went through the hole before it was closed, so its own answer would be wrong. */
    @Test
    void aHoleClosedBehindTheLastSearchLosesNothing() {
        blocks.room(new Cell(13, 100, 10), new Cell(50, 100, 10));
        blocks.set(new Cell(50, 101, 10), BlockShape.EMPTY);
        full();
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(2);
        ticksUntilSecondsLeft(2);
        settings.roomSpeed = 1;
        blocks.set(new Cell(5, 100, 5), BlockShape.EMPTY);
        for (int tick = 0; tick < 36; tick++) {
            tick();
        }
        assertThat(state()).isEqualTo(RoomState.LEAKING);
        assertThat(secondsLeft()).isEqualTo(1);

        blocks.set(HOLE, BlockShape.FULL);

        for (int tick = 0; tick < 200; tick++) {
            tick();
            assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        }
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void aDoorThatKeepsMovingDoesNotHoldTheAirWhenTheSearchIsSlow() {
        full();
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(2);
        assertThat(state()).isEqualTo(RoomState.LEAKING);
        settings.roomSpeed = 1;

        for (int tick = 0; tick < 13 * 20; tick++) {
            blocks.set(new Cell(5, 100, 5), BlockShape.EMPTY);
            tick();
        }

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void theSearchOfABrokenMachineStops() {
        settings.roomSpeed = 1;
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        assertThat(readsFor(this::tick)).isPositive();

        rooms.broken(MOON, MACHINE);

        assertThat(readsFor(() -> seconds(5))).isZero();
    }

    @Test
    void withTwoMachinesOffTheLaterEndCounts() {
        rooms.load(MOON, SECOND, SavedRoom.NEW, false);
        full();
        rooms.switchTo(MOON, MACHINE, false);
        seconds(100);
        rooms.switchTo(MOON, SECOND, false);

        assertThat(rooms.ending(INSIDE)).contains(new RoomEnd(false, 300));
    }

    @Test
    void aRoomThatHeldAirIsUnsureUntilItIsSearchedAndThenFullAtOnce() {
        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.empty()), false);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.UNSURE);
        assertThat(rooms.around(new Spot(MOON, 200, 100, 10))).isEqualTo(RoomAir.NONE);
        assertThat(state()).isEqualTo(RoomState.SEARCHING);

        seconds(1);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void anEmptyRoomIsNotUnsureAfterLoading() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void aMachineThatWasOffKeepsOnlyTheTimeItHadLeft() {
        rooms.load(MOON, MACHINE, new SavedRoom(false, true, Optional.of(clock.now.plusSeconds(60))), false);
        seconds(5);
        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);

        seconds(56);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void airThatRanOutWhileTheServerWasDownIsGone() {
        rooms.load(MOON, MACHINE, new SavedRoom(false, true, Optional.of(clock.now.minusSeconds(1))), false);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        seconds(5);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void aRoomThatWasLeakingAndIsClosedNowIsFull() {
        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.of(clock.now.plusSeconds(4))), false);

        seconds(30);

        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void theDoubtEndsAfterThirtySecondsAndTheLogNamesTheRoom() {
        blocks.notLoaded.add(new Cell(10, 100, 10).area());
        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.empty()), false);

        seconds(29);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.UNSURE);
        seconds(2);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        assertThat(log.lines).singleElement().asString().contains("10, 99, 10", MOON);
    }

    @Test
    void withGoodAirTheMachineIsNotNeededAndDoesNotSearch() {
        rooms.load(TestPlaces.GREEN, MACHINE, SavedRoom.NEW, false);
        rooms.load("default", MACHINE, SavedRoom.NEW, false);

        int reads = readsFor(() -> {
            for (int tick = 0; tick < 100; tick++) {
                rooms.tick(TestPlaces.GREEN, blocks);
                rooms.tick("default", blocks);
            }
        });

        assertThat(reads).isZero();
        assertThat(rooms.status(TestPlaces.GREEN, MACHINE).orElseThrow().state())
                .isEqualTo(RoomState.NOT_NEEDED);
        assertThat(rooms.status("default", MACHINE).orElseThrow().state()).isEqualTo(RoomState.NOT_NEEDED);
    }

    @Test
    void itWorksWhereTheAirIsUnknown() {
        rooms.load(TestPlaces.FOG, MACHINE, SavedRoom.NEW, false);
        for (int tick = 0; tick < 12 * 20; tick++) {
            clock.now = clock.now.plusMillis(50);
            rooms.tick(TestPlaces.FOG, blocks);
        }

        assertThat(rooms.around(new Spot(TestPlaces.FOG, 11.5, 100.5, 11.5))).isEqualTo(RoomAir.FULL);
    }

    @Test
    void anUnloadedMachineKeepsItsRoomWhileAPlayerIsNear() {
        full();
        rooms.playerAt(PLAYER, INSIDE);
        rooms.unload(MOON, MACHINE);
        seconds(60);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(state()).isEqualTo(RoomState.NOT_LOADED);

        rooms.playerAt(PLAYER, new Spot(MOON, 75.5, 100.5, 10.5));
        seconds(2);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        assertThat(rooms.status(MOON, MACHINE)).isEmpty();
    }

    @Test
    void aPlayerAtTheSamePositionInAnotherWorldIsNotNear() {
        full();
        rooms.playerAt(PLAYER, new Spot(TestPlaces.FOG, 11.5, 100.5, 11.5));
        rooms.unload(MOON, MACHINE);
        seconds(2);

        assertThat(rooms.status(MOON, MACHINE)).isEmpty();
    }

    @Test
    void anUnloadedMachineIsSearchedAgainWhenItLoads() {
        full();
        rooms.playerAt(PLAYER, INSIDE);
        rooms.unload(MOON, MACHINE);
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(20);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);

        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.empty()), false);
        seconds(2);
        assertThat(state()).isEqualTo(RoomState.LEAKING);
    }

    @Test
    void timeThatWasRunningOutGoesOnWhileTheMachineIsUnloaded() {
        full();
        rooms.playerAt(PLAYER, INSIDE);
        blocks.set(HOLE, BlockShape.EMPTY);
        seconds(3);
        rooms.unload(MOON, MACHINE);

        seconds(10);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void landThatUnloadsAtTheFarEndChangesNothing() {
        blocks.room(new Cell(9, 99, 9), new Cell(40, 101, 11));
        full();
        blocks.notLoaded.add(new Cell(32, 100, 10).area());

        seconds(30);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(state()).isEqualTo(RoomState.NOT_LOADED);
        blocks.notLoaded.clear();
        seconds(3);
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void theHeadHasToBeOnTheInnerSideOfAClosedDoor() {
        blocks.set(HOLE, DOOR);
        full();

        assertThat(rooms.around(new Spot(MOON, 12.1, 100.5, 10.5))).isEqualTo(RoomAir.FULL);
        assertThat(rooms.around(new Spot(MOON, 12.9, 100.5, 10.5))).isEqualTo(RoomAir.NONE);
    }

    @Test
    void whoStandsInADoorThatOpensStillHasTheAirOfTheRoom() {
        Cell west = new Cell(8, 100, 10);
        blocks.set(west, DOOR);
        full();
        Spot inTheDoor = new Spot(MOON, 8.9, 100.5, 10.5);
        assertThat(rooms.around(inTheDoor)).isEqualTo(RoomAir.FULL);

        blocks.set(west, DOOR_OPEN);

        assertThat(rooms.around(inTheDoor)).isEqualTo(RoomAir.FULL);
        seconds(3);
        assertThat(state()).isEqualTo(RoomState.LEAKING);
        assertThat(rooms.around(inTheDoor)).isEqualTo(RoomAir.FULL);
    }

    @Test
    void askingAboutASpotReadsOneBlockAtMost() {
        full();

        assertThat(readsFor(() -> rooms.around(INSIDE))).isLessThanOrEqualTo(1);
        assertThat(readsFor(() -> rooms.around(new Spot(MOON, 60, 100, 10)))).isZero();
    }

    @Test
    void tellsWhatToSaveWheneverItChanges() {
        full();
        assertThat(changes.getLast())
                .isEqualTo(new RoomChange(
                        MOON,
                        MACHINE,
                        RoomState.FILLING,
                        RoomState.FULL,
                        new SavedRoom(true, true, Optional.empty()),
                        false,
                        false));

        rooms.switchTo(MOON, MACHINE, false);
        tick();
        RoomChange off = changes.getLast();
        assertThat(off.now()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(off.saved().on()).isFalse();
        assertThat(off.saved().air()).isTrue();
        assertThat(off.saved().airEnds().orElseThrow()).isAfter(clock.now.plusSeconds(298));

        seconds(301);
        assertThat(changes.getLast().saved()).isEqualTo(new SavedRoom(false, false, Optional.empty()));
        int before = changes.size();
        seconds(30);
        assertThat(changes).hasSize(before);
    }

    @Test
    void aMachineThatWasNotSearchedYetStillSavesWhatItHad() {
        SavedRoom saved = new SavedRoom(true, true, Optional.empty());
        blocks.notLoaded.add(MACHINE.area());
        rooms.load(MOON, MACHINE, saved, false);
        seconds(5);

        assertThat(changes).allSatisfy(change -> assertThat(change.saved()).isEqualTo(saved));
        rooms.switchTo(MOON, MACHINE, false);
        tick();
        SavedRoom off = changes.getLast().saved();
        assertThat(off.on()).isFalse();
        assertThat(off.air()).isTrue();
        assertThat(Duration.between(clock.now, off.airEnds().orElseThrow()))
                .isBetween(Duration.ofSeconds(299), Duration.ofSeconds(300));
    }

    @Test
    void aMachineOfAnotherModFillsAsMuchAsThatModSays() {
        others.limit = Optional.of(20);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, true);
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.TOO_BIG);
        assertThat(status().limit()).isEqualTo(20);

        others.limit = Optional.of(27);
        seconds(18);

        assertThat(state()).isEqualTo(RoomState.FULL);
        assertThat(others.asked).isEqualTo(MOON + MACHINE);
    }

    @Test
    void aMachineOfAnotherModNeverFillsMoreThanTheMost() {
        others.limit = Optional.of(Integer.MAX_VALUE);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, true);
        tick();

        assertThat(status().limit()).isEqualTo(32_768);
    }

    @ParameterizedTest
    @ValueSource(ints = {-5, 0, 1})
    void withoutPowerTheRoomKeepsItsAirForFiveMinutes(int answer) {
        others.limit = Optional.of(4096);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, true);
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.FULL);

        others.limit = answer == 1 ? Optional.empty() : Optional.of(answer);
        seconds(2);

        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(status().on()).isTrue();
        assertThat(secondsLeft()).isBetween(297, 300);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        seconds(301);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);

        others.limit = Optional.of(4096);
        seconds(13);
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    @Test
    void powerThatComesBackInTimeLosesNothing() {
        others.limit = Optional.of(4096);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, true);
        seconds(12);
        others.limit = Optional.of(0);
        seconds(100);

        others.limit = Optional.of(4096);
        seconds(2);

        assertThat(state()).isEqualTo(RoomState.FULL);
        seconds(300);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
    }

    @Test
    void loadingAgainWithoutPowerDoesNotGiveNewTime() {
        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.of(clock.now.plusSeconds(20))), true);
        seconds(5);
        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);

        seconds(16);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void switchedOffByItsOwnerItStaysOffWithPower() {
        others.limit = Optional.of(4096);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, true);
        seconds(12);

        rooms.switchTo(MOON, MACHINE, false);
        seconds(5);

        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(status().on()).isFalse();
    }

    @Test
    void otherModsAreAskedOnceASecondAndNotAboutTheBasicMachine() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        seconds(12);
        assertThat(others.questions).isZero();
        assertThat(state()).isEqualTo(RoomState.FULL);

        rooms.load(MOON, SECOND, SavedRoom.NEW, true);
        seconds(10);
        assertThat(others.questions).isBetween(9, 11);

        rooms.unload(MOON, SECOND);
        int before = others.questions;
        rooms.playerAt(PLAYER, INSIDE);
        seconds(5);
        assertThat(others.questions).isEqualTo(before);
    }

    @Test
    void otherModsAreNotAskedWhereTheAirIsGood() {
        rooms.load(TestPlaces.GREEN, MACHINE, SavedRoom.NEW, true);

        rooms.tick(TestPlaces.GREEN, blocks);

        assertThat(others.questions).isZero();
    }

    @Test
    void aBrokenMachineIsNotAskedAboutAnyMore() {
        others.limit = Optional.of(4096);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, true);
        seconds(12);
        int before = others.questions;

        rooms.broken(MOON, MACHINE);
        seconds(5);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(others.questions).isEqualTo(before);
    }

    @Test
    void aMachineOfAnotherModIsNotSearchedAgainWithoutAChange() {
        others.limit = Optional.of(100);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, true);
        seconds(12);

        assertThat(readsFor(() -> seconds(60))).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aLeakThatWasRunningGoesOnAfterLoading(boolean runByMod) {
        others.limit = Optional.of(4096);
        blocks.notLoaded.add(new Cell(10, 100, 10).area());
        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.of(clock.now.plusSeconds(4))), runByMod);
        seconds(3);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.UNSURE);

        seconds(2);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void anotherWorldCanAskAboutARoomWhileAModAnswers() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, true);
        others.whileAsked = () -> {
            FutureTask<RoomAir> elsewhere = new FutureTask<>(() -> rooms.around(INSIDE));
            Thread.ofVirtual().start(elsewhere);
            try {
                others.heard = elsewhere.get(2, TimeUnit.SECONDS);
            } catch (Exception e) {
                others.heard = null;
            }
        };

        tick();

        assertThat(others.heard).isEqualTo(RoomAir.NONE);
    }

    @ParameterizedTest
    @ValueSource(ints = {5, 2000})
    void aRoomKeepsItsAirUntilOtherModsWereAskedAboutItsWalls(int speed) {
        settings.roomSpeed = speed;
        blocks.set(HOLE, BlockShape.EMPTY);
        blocks.rules = AirBlocks.NOT_ASKED;
        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.empty()), false);
        tick();
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.UNSURE);

        blocks.set(HOLE, BlockShape.FULL);
        blocks.rules = 1;
        seconds(5);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(changes).allMatch(change -> change.saved().air());
    }

    @Test
    void aRoomKeepsItsAirWhenItsSearchIsTheFirstToReadABlock() {
        blocks.set(HOLE, BlockShape.EMPTY);
        blocks.whenRead = () -> blocks.rules = AirBlocks.NOT_ASKED;
        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.empty()), false);
        tick();
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.UNSURE);

        blocks.whenRead = () -> {};
        blocks.set(HOLE, BlockShape.FULL);
        blocks.rules = 1;
        seconds(5);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(changes).allMatch(change -> change.saved().air());
    }

    @Test
    void anAnswerThatChangesDuringASearchStartsItAgain() {
        settings.roomSpeed = 5;
        Cell floor = new Cell(10, 98, 10);
        blocks.set(floor, BlockShape.EMPTY);
        rooms.load(MOON, MACHINE, new SavedRoom(true, true, Optional.empty()), false);
        tick();

        blocks.set(floor, BlockShape.FULL);
        blocks.rules = 1;
        seconds(5);

        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(changes).allMatch(change -> change.saved().air());
    }

    @Test
    void aWorldMadeAgainDoesNotTakeOverTheOldAir() {
        full();

        rooms.closed(MOON);
        assertThat(rooms.status(MOON, MACHINE)).isEmpty();
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);

        assertThat(state()).isEqualTo(RoomState.SEARCHING);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.NONE);
    }

    @Test
    void aWorldThatOpensAgainIsReadAnewAndKeepsWhatItsBlockSaved() {
        full();
        SavedRoom saved = changes.getLast().saved();

        rooms.closed(MOON);
        rooms.load(MOON, MACHINE, saved, false);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.UNSURE);
        FakeBlocks opened = new FakeBlocks().room(new Cell(9, 99, 9), new Cell(11, 101, 11));
        int before = blocks.shapesRead;
        clock.now = clock.now.plusMillis(50);
        rooms.tick(MOON, opened);

        assertThat(state()).isEqualTo(RoomState.FULL);
        assertThat(rooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        assertThat(blocks.shapesRead).isEqualTo(before);
    }

    @Test
    void stationAirCountsItsOwnClosedRooms() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.FULL);
        assertThat(rooms.stationAir(INSIDE)).hasValue(27);
    }

    @Test
    void sharedCellsCountOnce() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        rooms.load(MOON, SECOND, SavedRoom.NEW, false);
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.FULL);
        // Both machines report the same closed room; the shared cells count once.
        assertThat(rooms.stationAir(INSIDE)).hasValue(27);
    }

    @Test
    void twoStationsCountOnlyTheirOwnArea() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        rooms.load(MOON, new Cell(97, 99, 97), SavedRoom.NEW, false);
        blocks.room(new Cell(96, 99, 96), new Cell(98, 101, 98));
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.FULL);
        // Station at chunk 0 counts its own maker, not the full maker 3 chunks away.
        assertThat(rooms.stationAir(INSIDE)).hasValue(27);
        // Station at chunk 3 counts its own maker, not the one at chunk 0.
        assertThat(rooms.stationAir(new Spot(MOON, 97.5, 100.5, 97.5))).hasValue(27);
    }

    @Test
    void unknownMakerGivesUnknownNotZero() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.FULL);
        rooms.unload(MOON, MACHINE);
        // Still known as an unloaded maker: unknown, not 0. A tick with no player near would drop it.
        assertThat(rooms.stationAir(INSIDE)).isEmpty();
    }

    @Test
    void switchedOffMakerGivesNothingNotUnknown() {
        full();
        rooms.switchTo(MOON, MACHINE, false);
        tick();
        assertThat(state()).isEqualTo(RoomState.SWITCHED_OFF);
        // A maker that holds no air gives nothing; it is not unknown.
        assertThat(rooms.stationAir(INSIDE)).hasValue(0);
    }

    @Test
    void oneStationChunkNotLoadedGivesUnknown() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.FULL);
        blocks.notLoaded.add(new Area(1, 3, 0)); // one of the 9 chunks around the station's chunk 0,0
        assertThat(rooms.stationAir(INSIDE)).isEmpty();
    }

    @Test
    void roomCrossingStationEdgeCountsOnlyInsideCells() {
        Cell edgeMachine = new Cell(62, 99, 10);
        blocks.room(new Cell(61, 99, 9), new Cell(65, 101, 11));
        rooms.load(MOON, edgeMachine, SavedRoom.NEW, false);
        seconds(12);
        assertThat(rooms.status(MOON, edgeMachine).orElseThrow().state()).isEqualTo(RoomState.FULL);
        // Station area around chunk 0 is chunks -1,0,1 (x -32..63): x 61-63 count, x 64-65 are in chunk 2, outside.
        assertThat(rooms.stationAir(INSIDE)).hasValue(27);
    }

    @Test
    void makerNotYetSearchedHasNoKnownCells() {
        Machine m = new Machine(MACHINE, new SavedRoom(true, true, Optional.empty()), false, clock.now);
        // Switched on with air known, but never searched: unknown -> no cells yet.
        assertThat(m.cells()).isEmpty();
    }

    private static final class Others implements AirServices {

        private Runnable whileAsked = () -> {};
        private RoomAir heard;

        private Optional<Integer> limit = Optional.empty();
        private String asked;
        private int questions;

        @Override
        public List<Tightness> holdsAir(String block) {
            return List.of();
        }

        @Override
        public Optional<Integer> airLimit(String world, Cell machine) {
            asked = world + machine;
            whileAsked.run();
            questions++;
            return limit;
        }
    }

    private void ticksUntilSecondsLeft(int seconds) {
        for (int tick = 0; tick < 300 && secondsLeft() > seconds; tick++) {
            tick();
        }
    }

    private void lose(String loss) {
        rooms.playerAt(PLAYER, new Spot(MOON, 200, 100, 200));
        switch (loss) {
            case "off" -> rooms.switchTo(MOON, MACHINE, false);
            case "broken" -> rooms.broken(MOON, MACHINE);
            default -> rooms.unload(MOON, MACHINE);
        }
    }

    private void full() {
        rooms.load(MOON, MACHINE, SavedRoom.NEW, false);
        seconds(12);
        assertThat(state()).isEqualTo(RoomState.FULL);
    }

    private int readsFor(Runnable action) {
        int before = blocks.shapesRead;
        action.run();
        return blocks.shapesRead - before;
    }

    private RoomStatus status() {
        return rooms.status(MOON, MACHINE).orElseThrow();
    }

    private RoomState state() {
        return status().state();
    }

    private int secondsLeft() {
        return status().secondsLeft();
    }

    private void seconds(int seconds) {
        for (int tick = 0; tick < seconds * 20; tick++) {
            tick();
        }
    }

    private void tick() {
        clock.now = clock.now.plusMillis(50);
        rooms.tick(MOON, blocks);
    }

    @Test
    void aSlowTickStopsTheSearchAfterHalfAMillisecondButStillDoesSome() {
        slow();
        for (int room = 0; room < 3; room++) {
            rooms.load(MOON, big(room), SavedRoom.NEW, false);
        }

        int most = mostReadInATick(300);

        // 64 positions are looked at between two looks at the time, each reading at most its own shape and six around,
        // and the start reads the machine once.
        assertThat(most).isBetween(64, 64 * 7 + 1);
        for (int room = 0; room < 3; room++) {
            assertThat(rooms.status(MOON, big(room)).orElseThrow().state()).isEqualTo(RoomState.FULL);
        }
    }

    @Test
    void theTimeLimitIsForAllRoomsTogether() {
        blocks.whenRead = () -> clock.now = clock.now.plusNanos(1_000);
        for (int room = 0; room < 20; room++) {
            Cell from = new Cell(200 + room * 8, 100, 200);
            blocks.room(from, new Cell(from.x() + 2, 102, 202));
            rooms.load(MOON, new Cell(from.x() + 1, 100, 201), SavedRoom.NEW, false);
        }

        // 500 reads fit in the time, and one more look of at most 64 positions can start just before its end.
        assertThat(mostReadInATick(100)).isLessThanOrEqualTo(500 + 64 * 7 + 1);
    }

    @Test
    void roomsThatKeepChangingWithSomeoneInThemDoNotStarveAnother() {
        slow();
        Cell quiet = big(2);
        int[] busy = {0, 1, 3, 4, 5, 6};
        for (int room = 0; room < 7; room++) {
            rooms.load(MOON, big(room), SavedRoom.NEW, false);
        }
        seconds(30);
        for (int room : busy) {
            Spot head = new Spot(MOON, big(room).x() + 0.5, 100.5, big(room).z() + 0.5);
            rooms.playerAt(PlayerId.of(new UUID(1, room)), head);
        }
        int before = rooms.status(MOON, quiet).orElseThrow().size();
        blocks.set(quiet.next(Side.values()[0]), BlockShape.FULL);

        for (int tick = 0; tick < 40 * 20; tick++) {
            if (tick % 20 == 0) {
                for (int room : busy) {
                    blocks.set(big(room).next(Side.values()[0]), tick % 40 == 0 ? BlockShape.FULL : BlockShape.EMPTY);
                }
            }
            tick();
        }

        assertThat(rooms.status(MOON, quiet).orElseThrow().size()).isEqualTo(before - 1);
    }

    @Test
    void theRoomIsSortedAsideAndUsedOnALaterTick() {
        List<Runnable> aside = new ArrayList<>();
        Rooms later = later(aside);
        later.load(MOON, MACHINE, SavedRoom.NEW, false);

        later.tick(MOON, blocks);
        later.tick(MOON, blocks);
        assertThat(aside).hasSize(1);
        assertThat(later.status(MOON, MACHINE).orElseThrow().state()).isEqualTo(RoomState.SEARCHING);

        aside.removeFirst().run();
        later.tick(MOON, blocks);
        assertThat(later.status(MOON, MACHINE).orElseThrow().state()).isEqualTo(RoomState.FILLING);
    }

    @Test
    void aRoomThatChangedWhileItWasSortedIsSearchedAgain() {
        List<Runnable> aside = new ArrayList<>();
        Rooms later = later(aside);
        later.load(MOON, MACHINE, SavedRoom.NEW, false);
        later.tick(MOON, blocks);

        blocks.set(HOLE, BlockShape.EMPTY);
        aside.removeFirst().run();
        later.tick(MOON, blocks);
        assertThat(later.status(MOON, MACHINE).orElseThrow().state()).isEqualTo(RoomState.SEARCHING);

        clock.now = clock.now.plusSeconds(2);
        later.tick(MOON, blocks);
        assertThat(later.status(MOON, MACHINE).orElseThrow().state()).isEqualTo(RoomState.OPEN);
    }

    @Test
    void aMachineThatGoesAwayWhileItsRoomIsSortedGetsNoRoom() {
        List<Consumer<Rooms>> ends = List.of(
                gone -> gone.broken(MOON, MACHINE),
                gone -> gone.unload(MOON, MACHINE),
                gone -> gone.closed(MOON),
                gone -> gone.switchTo(MOON, MACHINE, false),
                Rooms::stop);
        for (Consumer<Rooms> end : ends) {
            List<Runnable> aside = new ArrayList<>();
            Rooms later = later(aside);
            later.load(MOON, MACHINE, SavedRoom.NEW, false);
            later.tick(MOON, blocks);

            end.accept(later);
            aside.removeFirst().run();
            later.tick(MOON, blocks);
            clock.now = clock.now.plusSeconds(20);
            later.tick(MOON, blocks);

            assertThat(later.around(INSIDE)).isEqualTo(RoomAir.NONE);
        }
    }

    /** Slow ticks and late sorting change when a room is found, never which. */
    @Test
    void slowTicksAndLateSortingFindTheSameRoomsAirAndLeaks() {
        for (int seed = 0; seed < 20; seed++) {
            assertThat(found(seed, true)).as("seed %d", seed).isEqualTo(found(seed, false));
        }
    }

    private List<Object> found(int seed, boolean slow) {
        Random random = new Random(seed);
        FakeBlocks world = new FakeBlocks();
        FakeClock time = new FakeClock();
        List<Runnable> aside = new ArrayList<>();
        Rooms found = new Rooms(TestPlaces.all(), time, slow ? aside::add : Runnable::run);
        found.start(new FakePlaceSettings(), log);
        world.room(new Cell(0, 100, 0), new Cell(9, 107, 9));
        for (int block = 0; block < 150; block++) {
            Cell cell = new Cell(random.nextInt(10), 100 + random.nextInt(8), random.nextInt(10));
            world.set(cell, random.nextBoolean() ? BlockShape.FULL : DOOR);
        }
        if (slow) {
            world.whenRead = () -> time.now = time.now.plusNanos(10_000);
        }
        Cell machine = new Cell(4, 100, 4);
        found.load(MOON, machine, SavedRoom.NEW, false);
        List<Object> result = new ArrayList<>();
        for (int round = 0; round < 2; round++) {
            for (int tick = 0; tick < 900; tick++) {
                time.now = time.now.plusMillis(33);
                found.tick(MOON, world);
                aside.forEach(Runnable::run);
                aside.clear();
            }
            RoomStatus status = found.status(MOON, machine).orElseThrow();
            result.add(List.of(status.state(), status.size(), status.way(), status.toSky()));
            for (int x = 0; x < 10; x++) {
                for (int y = 100; y < 108; y++) {
                    for (int z = 0; z < 10; z++) {
                        result.add(found.around(new Spot(MOON, x + 0.3, y + 0.5, z + 0.5)));
                    }
                }
            }
            world.set(new Cell(-1, 100 + random.nextInt(8), random.nextInt(10)), BlockShape.EMPTY);
            world.set(new Cell(0, 100, 4), BlockShape.EMPTY);
        }
        return result;
    }

    private Rooms later(List<Runnable> aside) {
        Rooms later = new Rooms(TestPlaces.all(), clock, aside::add);
        later.start(settings, log);
        return later;
    }

    /** Every block read takes 10 microseconds, so half a millisecond is 50 of them. */
    private void slow() {
        blocks.whenRead = () -> clock.now = clock.now.plusNanos(10_000);
    }

    /** A machine in the middle of its own room of 1000 blocks. */
    private Cell big(int room) {
        Cell from = new Cell(100 + room * 20, 100, 100);
        Cell machine = new Cell(from.x() + 5, 100, 105);
        if (built.add(room)) {
            blocks.room(from, new Cell(from.x() + 9, 109, 109));
        }
        return machine;
    }

    private int mostReadInATick(int ticks) {
        int most = 0;
        for (int tick = 0; tick < ticks; tick++) {
            int before = blocks.shapesRead;
            tick();
            most = Math.max(most, blocks.shapesRead - before);
        }
        return most;
    }
}
