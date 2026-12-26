package net.ofatech.multiversaltale.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.model.room.RoomState;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerData;
import net.ofatech.multiversaltale.fakes.FakeWorldIds;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.Test;

class RoomServiceTest {

    private static final String MOON = TestPlaces.MOON;
    private static final Cell MACHINE = new Cell(-10, 99, 10);
    private static final PlayerId OWNER = PlayerId.of(new UUID(0, 1));
    private static final PlayerId STRANGER = PlayerId.of(new UUID(0, 2));

    @Test
    void answersAboutSpotsAndSwitchesWithTheRightsOfThePlayer() {
        FakeClock clock = new FakeClock();
        Rooms rooms = new Rooms(TestPlaces.all(), clock, Runnable::run);
        AirMakers makers = new AirMakers(
                rooms,
                (who, node) -> false,
                new FakePlayerData(),
                TestPlaces.all(),
                world -> false,
                new FakeWorldIds(),
                new RecordingLog());
        RoomService api = new RoomService(rooms, makers);
        rooms.start(new FakePlaceSettings(), new RecordingLog());
        FakeBlocks blocks = new FakeBlocks().room(new Cell(-11, 99, 9), new Cell(-9, 101, 11));
        makers.placed(MOON, MACHINE, Optional.of(OWNER), false);
        for (int tick = 0; tick < 240; tick++) {
            clock.now = clock.now.plusMillis(50);
            rooms.tick(MOON, blocks);
        }

        assertThat(api.at(new Spot(MOON, -8.5, 100.5, 10.5))).isEqualTo(RoomAir.FULL);
        assertThat(api.at(new Spot(MOON, -5.5, 100.5, 10.5))).isEqualTo(RoomAir.NONE);

        Spot machine = new Spot(MOON, -9.4, 99.9, 10.2);
        assertThat(api.switchMachine(STRANGER, machine, false).error().code()).isEqualTo("Room.NotYours");
        assertThat(api.switchMachine(OWNER, machine, false).isSuccess()).isTrue();
        assertThat(rooms.status(MOON, MACHINE).orElseThrow().state()).isEqualTo(RoomState.SWITCHED_OFF);
        assertThat(blocks.shape(MACHINE)).isEqualTo(BlockShape.EMPTY);
    }
}
