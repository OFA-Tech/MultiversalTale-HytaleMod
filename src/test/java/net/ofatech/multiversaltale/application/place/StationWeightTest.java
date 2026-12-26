package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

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
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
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
        new StationModule(
                        stations,
                        null,
                        null,
                        null,
                        drifting,
                        rooms,
                        null,
                        null,
                        turn -> {},
                        null,
                        null,
                        new SpaceAreas(places, new net.ofatech.multiversaltale.fakes.NoMovers(), null, null, null),
                        new StationHits(stations, null, places, null, null, null, null, null),
                        null)
                .start(new ModuleContext(nothing(), null, events, null, new RecordingLog()));
        FakeFloatingBody body = new FakeFloatingBody(PlayerId.of(UUID.randomUUID()));

        body.position = new Vec(10.5, 100, 10.5);
        turn.take(body, 1 / 30.0);
        assertThat(body.moving).isNull();

        body.position = new Vec(30.5, 100, 10.5);
        turn.take(body, 1 / 30.0);
        assertThat(body.moving).isNotNull();
    }

    @Test
    void aDrifterKeepsTheirSpeedTurnedWithTheAreaTheyCrossInto() {
        PlaceCatalog empty = new PlaceCatalog(
                List.of(new PlaceSheet(
                        "test:space",
                        "name",
                        "none",
                        "weather",
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        true,
                        List.of())),
                List.of());
        Places places = Places.withoutOwners(() -> empty);
        DriftModule drifting = new DriftModule(
                places,
                everyTick -> turn = everyTick,
                new OpenBodies(places, null, null),
                new DomainEventBus(new RecordingLog()));
        drifting.setup(null);
        SpaceAreas.Step[] step = new SpaceAreas.Step[1];
        int[] stuck = new int[1];
        drifting.crossWith(new DriftModule.Areas() {
            @Override
            public Optional<SpaceAreas.Step> step(PlayerId player, Spot feet, double seconds) {
                return Optional.ofNullable(step[0]);
            }

            @Override
            public void forget(PlayerId player) {}

            @Override
            public List<OpenSpace.Seen> view(Spot feet) {
                return List.of();
            }

            @Override
            public void stuck(PlayerId player) {
                stuck[0]++;
            }
        });
        FakeFloatingBody body = new FakeFloatingBody(PlayerId.of(UUID.randomUUID()));
        body.position = new Vec(10.5, 100, 10.5);
        body.ownSpeed = new Vec(3, 0, 0);
        turn.take(body, 0.05);

        Spot to = new Spot(body.world, -5_000, 100, 7);
        SpaceAreas.Step move = new SpaceAreas.Step(to, Math.PI / 2, false, SpaceAreas.Step.Kind.MOVE);

        // Asked for, and Hytale does not do it: they fly on exactly as before, also once told.
        body.refusesToMove = true;
        step[0] = move;
        turn.take(body, 0.05);
        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));
        step[0] = move.as(SpaceAreas.Step.Kind.FAILED);
        turn.take(body, 0.05);
        step[0] = null;
        turn.take(body, 0.05);
        assertThat(stuck[0]).isEqualTo(1);
        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));

        body.refusesToMove = false;
        step[0] = move;
        turn.take(body, 0.05);
        step[0] = move.as(SpaceAreas.Step.Kind.ARRIVED);
        turn.take(body, 0.05);
        step[0] = null;
        turn.take(body, 0.05);

        assertThat(body.movedTo).isEqualTo(to);
        assertThat(body.turned).isEqualTo(Math.PI / 2);
        assertThat(body.moving.x()).isCloseTo(0, within(1e-9));
        assertThat(body.moving.z()).isCloseTo(3, within(1e-9));

        step[0] = new SpaceAreas.Step(body.feet(), 0, true, SpaceAreas.Step.Kind.ARRIVED);
        turn.take(body, 0.05);
        assertThat(body.stops).isEqualTo(1);

        // Flying, passed out or riding, Hytale or the mount holds them: they are moved all the same.
        body.canFloat = false;
        body.movedTo = null;
        step[0] = move;
        turn.take(body, 0.05);
        assertThat(body.movedTo).isEqualTo(to);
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
