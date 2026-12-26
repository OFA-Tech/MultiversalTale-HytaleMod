package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.room.FakeBlocks;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** On a station, or anywhere in space, there is weight inside a room that holds air and none outside it. */
class StationWeightTest {

    private Floating.Turn turn;

    @Test
    void thereIsWeightInARoomFullOfAirAndNoneOutside() {
        FakeClock clock = new FakeClock();
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet space = new PlaceSheet(
                "test:space",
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
        Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space), List.of()));
        Rooms rooms = new Rooms(places, clock, Runnable::run);
        rooms.start(new FakePlaceSettings(), new RecordingLog());
        FakeBlocks blocks = new FakeBlocks();
        blocks.room(new Cell(9, 99, 9), new Cell(11, 101, 11));
        rooms.load("test_space", new Cell(9, 99, 9), SavedRoom.NEW, false);
        for (int tick = 0; tick < 12 * 20; tick++) {
            clock.now = clock.now.plusMillis(50);
            rooms.tick("test_space", blocks);
        }
        DomainEventBus events = new DomainEventBus(new RecordingLog());
        DriftModule drifting =
                new DriftModule(places, everyTick -> turn = everyTick, new OpenBodies(places, null, null), events);
        drifting.setup(null);
        Stations stations = new Stations(null, null, null, null, places, null, null, null, events, null);
        new StationModule(stations, null, null, null, drifting, rooms, null, null, null, null, null)
                .start(new ModuleContext(nothing(), null, events, null, new RecordingLog()));
        FakeFloatingBody body = new FakeFloatingBody(PlayerId.of(UUID.randomUUID()));

        body.position = new Vec(10.5, 100, 10.5);
        turn.take(body, 1 / 30.0);
        assertThat(body.moving).isNull();

        body.position = new Vec(30.5, 100, 10.5);
        turn.take(body, 1 / 30.0);
        assertThat(body.moving).isNotNull();
    }

    private static Capabilities nothing() {
        return new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> type) {
                return Optional.empty();
            }
        };
    }
}
