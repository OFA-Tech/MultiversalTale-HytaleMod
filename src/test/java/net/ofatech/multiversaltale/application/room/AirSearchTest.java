package net.ofatech.multiversaltale.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import net.ofatech.multiversaltale.application.room.AirSearch.End;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Box;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Room;
import net.ofatech.multiversaltale.domain.model.room.Side;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AirSearchTest {

    private static final int LIMIT = 4096;
    private static final int REACH = 64;
    private static final Cell MACHINE = new Cell(10, 100, 10);
    private static final BlockShape LOWER_SLAB = BlockShape.of(List.of(new Box(0, 0, 0, 1, 0.5, 1)));
    private static final BlockShape DOOR = BlockShape.of(List.of(new Box(0, 0, 0.4, 1, 1, 0.6)));

    private final FakeBlocks blocks = new FakeBlocks();

    @Test
    void aClosedRoomIsEveryFreeBlockInsideAndNoWall() {
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11));
        AirSearch search = finished(LIMIT, REACH);

        assertThat(search.end()).contains(End.CLOSED);
        assertThat(search.room().orElseThrow().size()).isEqualTo(27);
        assertThat(search.room().orElseThrow().has(new Cell(11, 101, 11), 0)).isTrue();
        assertThat(search.room().orElseThrow().has(new Cell(12, 101, 11))).isFalse();
        assertThat(search.way()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource
    void aHoleInAnySideOpensItAndTheWayGoesThroughTheHole(Side side) {
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11));
        Cell hole = new Cell(MACHINE.x() + 2 * side.x, MACHINE.y() + 2 * side.y, MACHINE.z() + 2 * side.z);
        blocks.set(hole, BlockShape.EMPTY);
        AirSearch search = finished(LIMIT, REACH);

        assertThat(search.end()).isPresent().get().isNotEqualTo(End.CLOSED);
        if (side == Side.UP) {
            assertThat(search.way()).containsExactly(MACHINE);
        } else {
            assertThat(search.way()).startsWith(MACHINE, MACHINE.next(side)).contains(hole);
        }
        if (side != Side.DOWN) {
            assertThat(search.end()).contains(End.OPEN);
            assertThat(blocks.openToSky(search.way().getLast())).isTrue();
        }
    }

    @Test
    void theWayIsUnbroken() {
        blocks.room(new Cell(5, 100, 10), new Cell(30, 100, 10));
        blocks.set(new Cell(30, 101, 10), BlockShape.EMPTY);
        List<Cell> way = finished(LIMIT, REACH).way();

        for (int i = 1; i < way.size(); i++) {
            Cell before = way.get(i - 1);
            Cell here = way.get(i);
            assertThat(Math.abs(here.x() - before.x())
                            + Math.abs(here.y() - before.y())
                            + Math.abs(here.z() - before.z()))
                    .isEqualTo(1);
        }
        assertThat(way).hasSize(21).endsWith(new Cell(30, 100, 10));
    }

    @Test
    void aGapAsHighAsASlabIsAHole() {
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11));
        blocks.set(new Cell(12, 100, 10), LOWER_SLAB);

        assertThat(finished(LIMIT, REACH).end()).contains(End.OPEN);
    }

    @Test
    void theRoomEndsInTheMiddleOfAClosedDoor() {
        Cell door = new Cell(10, 100, 12);
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11)).set(door, DOOR);
        AirSearch search = finished(LIMIT, REACH);

        assertThat(search.end()).contains(End.CLOSED);
        assertThat(search.room().orElseThrow().size()).isEqualTo(28);
        assertThat(search.room().orElseThrow().has(door, DOOR.pocketAt(0.5, 0.5, 0.1)))
                .isTrue();
        assertThat(search.room().orElseThrow().has(door, DOOR.pocketAt(0.5, 0.5, 0.9)))
                .isFalse();
    }

    @Test
    void exactlyTheLimitFitsAndOneMoreDoesNot() {
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11));

        assertThat(finished(27, REACH).end()).contains(End.CLOSED);
        assertThat(finished(26, REACH).end()).contains(End.TOO_BIG);
        assertThat(finished(26, REACH).way()).isNotEmpty();
        assertThat(finished(26, REACH).room()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource
    void aTunnelMayReachTheDistanceLimitAndNotOneBlockFurther(Side side) {
        Cell end = new Cell(MACHINE.x() + 9 * side.x, MACHINE.y() + 9 * side.y, MACHINE.z() + 9 * side.z);
        blocks.room(
                new Cell(Math.min(10, end.x()), Math.min(100, end.y()), Math.min(10, end.z())),
                new Cell(Math.max(10, end.x()), Math.max(100, end.y()), Math.max(10, end.z())));

        assertThat(finished(LIMIT, 9).end()).contains(End.CLOSED);
        assertThat(finished(LIMIT, 8).end()).contains(End.TOO_BIG);
        assertThat(finished(LIMIT, 8).way()).endsWith(end);
    }

    @Test
    void stopsAtLandThatIsNotLoadedWithoutReadingIt() {
        blocks.room(new Cell(9, 99, 9), new Cell(40, 101, 11));
        blocks.notLoaded.add(new Area(1, 3, 0));

        assertThat(finished(LIMIT, REACH).end()).contains(End.NOT_LOADED);
    }

    @Test
    void landThatIsNotLoadedDoesNotMatterBehindAClosedFace() {
        blocks.room(new Cell(9, 99, 9), new Cell(31, 101, 11));
        blocks.fill(new Cell(31, 99, 9), new Cell(31, 101, 11), BlockShape.of(List.of(new Box(0.5, 0, 0, 1, 1, 1))));
        blocks.notLoaded.add(new Area(1, 3, 0));

        assertThat(finished(LIMIT, REACH).end()).contains(End.CLOSED);
    }

    @Test
    void aMachineOnLandThatIsNotLoadedIsNotRead() {
        blocks.notLoaded.add(MACHINE.area());

        assertThat(finished(LIMIT, REACH).end()).contains(End.NOT_LOADED);
    }

    @Test
    void doesNoMoreThanItMayInOneTurn() {
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11));
        AirSearch search = new AirSearch(blocks, MACHINE, LIMIT, REACH);

        assertThat(search.run(10)).isEqualTo(10);
        assertThat(search.end()).isEmpty();
        assertThat(blocks.shapesRead).isLessThanOrEqualTo(1 + 10 * 7);
        assertThat(search.run(10)).isEqualTo(10);
        assertThat(search.run(10)).isEqualTo(7);
        assertThat(search.end()).contains(End.CLOSED);
        assertThat(search.run(10)).isZero();
    }

    @Test
    void aMachineThatFillsItsBlockStillFindsItsRoom() {
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11)).set(MACHINE, BlockShape.FULL);

        assertThat(finished(LIMIT, REACH).end()).contains(End.CLOSED);
        assertThat(finished(LIMIT, REACH).room().orElseThrow().size()).isEqualTo(27);
    }

    @Test
    void aMachineSetIntoTheWallAsAFullBlockIsAHole() {
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11)).set(new Cell(12, 100, 10), BlockShape.FULL);

        assertThat(finished(new AirSearch(blocks, new Cell(12, 100, 10), LIMIT, REACH))
                        .end())
                .contains(End.OPEN);
    }

    @Test
    void noticesAChangeInTheRoomOrItsWallsDuringTheSearchAndAfterIt() {
        blocks.room(new Cell(25, 99, 9), new Cell(31, 101, 11));
        AirSearch search = new AirSearch(blocks, new Cell(28, 100, 10), LIMIT, REACH);
        search.run(5);
        assertThat(search.changed()).isFalse();

        blocks.set(new Cell(28, 100, 10), BlockShape.EMPTY);
        assertThat(search.changed()).isTrue();

        AirSearch again = finished(new AirSearch(blocks, new Cell(28, 100, 10), LIMIT, REACH));
        assertThat(again.changed()).isFalse();
        blocks.set(new Cell(200, 100, 10), BlockShape.FULL);
        assertThat(again.changed()).isFalse();
        blocks.set(new Cell(32, 100, 10), BlockShape.EMPTY);
        assertThat(again.changed()).isTrue();
    }

    /** A search takes several ticks, and the chunk it was reading can be gone at the next one. */
    @Test
    void landThatUnloadsBetweenTwoTurnsEndsTheSearchWithoutReadingIt() {
        blocks.room(new Cell(9, 99, 9), new Cell(40, 101, 11));
        AirSearch search = new AirSearch(blocks, MACHINE, LIMIT, REACH);
        search.run(5);
        blocks.notLoaded.add(MACHINE.area());

        search.run(5);

        assertThat(search.end()).contains(End.NOT_LOADED);
        assertThat(search.changed()).isFalse();
        blocks.notLoaded.clear();
        assertThat(search.changed()).isTrue();
    }

    @Test
    void landThatLoadsOrUnloadsIsAChange() {
        blocks.room(new Cell(9, 99, 9), new Cell(40, 101, 11));
        AirSearch whole = finished(LIMIT, REACH);
        blocks.notLoaded.add(new Area(1, 3, 0));
        assertThat(whole.changed()).isTrue();

        AirSearch cut = finished(LIMIT, REACH);
        assertThat(cut.changed()).isFalse();
        blocks.notLoaded.clear();
        assertThat(cut.changed()).isTrue();
    }

    @Test
    void aRoomFarFromTheMiddleOfTheWorldWorksTheSame() {
        Cell machine = new Cell(-100_000, 5, -70_001);
        blocks.room(new Cell(-100_001, 4, -70_002), new Cell(-99_999, 6, -70_000));
        AirSearch search = finished(new AirSearch(blocks, machine, LIMIT, REACH));

        assertThat(search.end()).contains(End.CLOSED);
        assertThat(search.room().orElseThrow().size()).isEqualTo(27);
    }

    @Test
    void theReachNeverGoesPastWhatARoomCanKeep() {
        blocks.room(new Cell(10, 100, 10), new Cell(300, 100, 10));
        AirSearch search = finished(LIMIT, 1000);

        assertThat(search.end()).contains(End.TOO_BIG);
        assertThat(search.way()).hasSize(Room.MOST_REACH + 2);
    }

    private AirSearch finished(int limit, int reach) {
        return finished(new AirSearch(blocks, MACHINE, limit, reach));
    }

    private static AirSearch finished(AirSearch search) {
        for (int turn = 0; turn < 100 && search.end().isEmpty(); turn++) {
            search.run(1000);
        }
        return search;
    }
}
