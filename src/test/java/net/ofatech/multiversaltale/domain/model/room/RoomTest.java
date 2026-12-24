package net.ofatech.multiversaltale.domain.model.room;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RoomTest {

    private static final Cell MACHINE = new Cell(-1000, 100, 5000);

    @ParameterizedTest
    @CsvSource({"0, 0, 0, 0", "127, 127, 127, 255", "-127, -127, -127, 0", "-1, 5, -90, 7"})
    void anEntryKeepsThePositionAndThePocket(int x, int y, int z, int pocket) {
        Cell cell = new Cell(MACHINE.x() + x, MACHINE.y() + y, MACHINE.z() + z);
        int entry = Room.entry(MACHINE, cell, pocket);

        assertThat(entry).isNotZero();
        assertThat(Room.cell(MACHINE, entry)).isEqualTo(cell);
        assertThat(Room.pocket(entry)).isEqualTo(pocket);
    }

    @Test
    void knowsItsPocketsAndItsBlocks() {
        Cell pane = new Cell(-1001, 100, 5000);
        Room room = new Room(MACHINE, new int[] {Room.entry(MACHINE, pane, 1), Room.entry(MACHINE, MACHINE, 0)});

        assertThat(room.size()).isEqualTo(2);
        assertThat(room.has(MACHINE, 0)).isTrue();
        assertThat(room.has(pane, 1)).isTrue();
        assertThat(room.has(pane, 0)).isFalse();
        assertThat(room.has(pane)).isTrue();
        assertThat(room.has(MACHINE)).isTrue();
        assertThat(room.has(pane.next(Side.WEST))).isFalse();
        assertThat(room.has(MACHINE.next(Side.EAST))).isFalse();
    }

    @Test
    void anAreaIs32BlocksASide() {
        assertThat(new Cell(31, 32, -1).area()).isEqualTo(new Area(0, 1, -1));
        assertThat(new Cell(-33, 0, 64).area()).isEqualTo(new Area(-2, 0, 2));
    }

    @Test
    void aSpotFarAwayIsNotMistakenForOneInside() {
        Room room = new Room(MACHINE, new int[] {Room.entry(MACHINE, MACHINE, 0)});

        assertThat(room.has(new Cell(MACHINE.x() + 256, MACHINE.y(), MACHINE.z()), 0))
                .isFalse();
        assertThat(room.has(new Cell(MACHINE.x() + 256, MACHINE.y(), MACHINE.z())))
                .isFalse();
    }
}
