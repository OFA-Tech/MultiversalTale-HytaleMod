package net.ofatech.multiversaltale.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.Test;

/** Room size, reach and speed through a real Rooms search driven by the real settings.
 *  Values a server can really save: size 64-32768, reach 8-127, speed 100-20000. */
class RoomSettingTest {

    private static final String MOON = TestPlaces.MOON;
    private static final Spot FEET_IN_ROOM = new Spot(MOON, 11.5, 99.5, 11.5);
    private static final Spot FEET_IN_TUNNEL = new Spot(MOON, 22.5, 99.5, 10.5);
    private static final PlayerId PLAYER = PlayerId.of(new UUID(0, 1));

    private final FakeClock clock = new FakeClock();
    private final RecordingLog log = new RecordingLog();

    private Rooms rooms(RealPlaceSettings real) {
        Rooms r = new Rooms(TestPlaces.all(), clock, Runnable::run);
        r.start(real.settings, log);
        r.stationCoverage(spot -> "station");
        return r;
    }

    @Test
    void roomSize64TooSmallForA100CellRoomBut100ClosesIt() {
        // A sealed 5x4x5 room holds exactly 100 air cells.
        FakeBlocks blocks = new FakeBlocks();
        blocks.room(new Cell(9, 98, 9), new Cell(13, 101, 13));

        // Size 64, the smallest a server may save: 100 cells do not fit, so too big.
        RealPlaceSettings small = new RealPlaceSettings();
        small.stored.put("multiversaltale:room-size", 64);
        Rooms undersized = rooms(small);
        undersized.stationFeet(PLAYER, FEET_IN_ROOM);
        undersized.tick(MOON, blocks);
        assertThat(undersized.closedSpace(FEET_IN_ROOM, "station")).contains(AirSearch.End.TOO_BIG);

        // Size 100 fits the room exactly: closed.
        RealPlaceSettings big = new RealPlaceSettings();
        big.stored.put("multiversaltale:room-size", 100);
        Rooms sized = rooms(big);
        sized.stationFeet(PLAYER, FEET_IN_ROOM);
        sized.tick(MOON, blocks);
        assertThat(sized.closedSpace(FEET_IN_ROOM, "station")).contains(AirSearch.End.CLOSED);
    }

    @Test
    void roomReach8TooShortForATunnelBut16ClosesIt() {
        // A sealed straight tunnel 13 cells long: machine at one end, feet at the other, 12 cells away.
        FakeBlocks blocks = new FakeBlocks();
        blocks.room(new Cell(10, 99, 10), new Cell(22, 99, 10));

        // Reach 8, the smallest a server may save: the far end is out of reach, so too big.
        RealPlaceSettings near = new RealPlaceSettings();
        near.stored.put("multiversaltale:room-reach", 8);
        Rooms shortReach = rooms(near);
        shortReach.stationFeet(PLAYER, FEET_IN_TUNNEL);
        shortReach.tick(MOON, blocks);
        assertThat(shortReach.closedSpace(FEET_IN_TUNNEL, "station")).contains(AirSearch.End.TOO_BIG);

        // Reach 16 reaches the far end: closed.
        RealPlaceSettings far = new RealPlaceSettings();
        far.stored.put("multiversaltale:room-reach", 16);
        Rooms longReach = rooms(far);
        longReach.stationFeet(PLAYER, FEET_IN_TUNNEL);
        longReach.tick(MOON, blocks);
        assertThat(longReach.closedSpace(FEET_IN_TUNNEL, "station")).contains(AirSearch.End.CLOSED);
    }

    @Test
    void roomSpeed100NeedsMoreThanOneTickBut2000ClosesInOne() {
        // A sealed 10x5x10 room holds 500 air cells, below the default size 4096 and reach 64.
        FakeBlocks blocks = new FakeBlocks();
        blocks.room(new Cell(5, 98, 5), new Cell(14, 102, 14));
        Spot inside = new Spot(MOON, 10.5, 100.5, 10.5);

        // Speed 100 searches 100 blocks a tick: not closed after one tick.
        RealPlaceSettings slow = new RealPlaceSettings();
        slow.stored.put("multiversaltale:room-speed", 100);
        Rooms delayed = rooms(slow);
        delayed.stationFeet(PLAYER, inside);
        delayed.tick(MOON, blocks);
        assertThat(delayed.closedSpace(inside, "station")).isEmpty();

        // But enough ticks finish it.
        for (int tick = 0; tick < 10 && delayed.closedSpace(inside, "station").isEmpty(); tick++) {
            delayed.tick(MOON, blocks);
        }
        assertThat(delayed.closedSpace(inside, "station")).contains(AirSearch.End.CLOSED);

        // Speed 2000 searches all 500 blocks in one tick: closed at once.
        RealPlaceSettings fast = new RealPlaceSettings();
        fast.stored.put("multiversaltale:room-speed", 2000);
        Rooms quick = rooms(fast);
        quick.stationFeet(PLAYER, inside);
        quick.tick(MOON, blocks);
        assertThat(quick.closedSpace(inside, "station")).contains(AirSearch.End.CLOSED);
    }
}
