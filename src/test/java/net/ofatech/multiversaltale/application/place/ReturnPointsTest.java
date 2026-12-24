package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.place.ReturnStore;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReturnPointsTest {

    private static final Spot HOME = new Spot("default", 1, 64, 2);
    private static final Spot MOON = new Spot("test_moon", 0, 100, 0);
    private static final Spot MARS = new Spot("test_mars", 0, 100, 0);

    /** A world we made for a place that has no sheet any more. */
    private static final Spot REMOVED = new Spot("test_removed", 0, 100, 0);

    private final Store store = new Store();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private final FakeBody ana = new FakeBody(HOME);
    private final PlayerId player = ana.player();
    private ReturnPoints points;

    @BeforeEach
    void start() {
        points = new ReturnPoints(
                Places.withoutOwners(
                        () -> new PlaceCatalog(List.of(place("test:moon"), place("test:mars")), List.of())),
                turns::add,
                REMOVED.world()::equals);
        start(Optional.of(store));
    }

    @Test
    void remembersWhereThePlayerLeftAnOrdinaryWorld() {
        assertThat(points.leave(player, HOME)).isTrue();

        assertThat(points.of(player)).contains(HOME);
    }

    @Test
    void goingFromOnePlaceToAnotherKeepsTheFirstPoint() {
        points.leave(player, HOME);
        beIn(MOON);

        assertThat(points.leave(player, MOON)).isTrue();
        beIn(MARS);

        assertThat(points.of(player)).contains(HOME);
    }

    @Test
    void aPointThatCannotBeSavedStopsTheTrip() {
        store.works = false;

        assertThat(points.leave(player, HOME)).isFalse();
    }

    @Test
    void withoutAStoreNoTripStarts() {
        ReturnPoints alone = new ReturnPoints(
                Places.withoutOwners(() -> new PlaceCatalog(List.of(), List.of())), turn -> {}, world -> false);

        assertThat(alone.leave(player, HOME)).isFalse();
        assertThat(alone.of(player)).isEmpty();
    }

    @Test
    void waitingToLeaveDoesNotEraseIt() {
        points.leave(player, HOME);
        beIn(HOME);
        beIn(HOME);

        assertThat(points.of(player)).contains(HOME);
    }

    @Test
    void arrivingInAnyOrdinaryWorldErasesIt() {
        points.leave(player, HOME);
        beIn(MOON);
        assertThat(points.of(player)).contains(HOME);

        beIn(new Spot("another", 0, 0, 0));

        assertThat(points.of(player)).isEmpty();
    }

    @Test
    void aPlaceRemovedWithThePlayerInItKeepsItUntilTheyAreBack() {
        points.leave(player, HOME);
        beIn(REMOVED);
        leaveServer();
        beIn(REMOVED);
        assertThat(points.of(player)).contains(HOME);

        beIn(HOME);
        assertThat(points.of(player)).isEmpty();
    }

    @Test
    void goingOnFromARemovedPlaceKeepsTheFirstPoint() {
        points.leave(player, HOME);
        beIn(REMOVED);

        assertThat(points.leave(player, REMOVED)).isTrue();

        assertThat(points.of(player)).contains(HOME);
    }

    @Test
    void aTripThatFailedErasesIt() {
        points.leave(player, HOME);
        points.stayed(player);
        beIn(HOME);

        assertThat(points.of(player)).isEmpty();
    }

    @Test
    void aSecondTripWorksLikeTheFirst() {
        points.leave(player, HOME);
        beIn(MOON);
        beIn(HOME);
        Spot elsewhere = new Spot("default", 500, 70, 500);

        points.leave(player, elsewhere);
        beIn(elsewhere);
        beIn(MOON);

        assertThat(points.of(player)).contains(elsewhere);

        beIn(HOME);
        assertThat(points.of(player)).isEmpty();
    }

    @Test
    void joiningInAPlaceKeepsItAndJoiningAtHomeErasesIt() {
        points.leave(player, HOME);
        beIn(MOON);
        leaveServer();
        beIn(MOON);
        assertThat(points.of(player)).contains(HOME);

        leaveServer();
        beIn(HOME);
        assertThat(points.of(player)).isEmpty();
    }

    @Test
    void loggingOutWhileWaitingToLeaveLeavesNothingBehind() {
        points.leave(player, HOME);
        leaveServer();
        beIn(HOME);

        assertThat(points.of(player)).isEmpty();
    }

    @Test
    void theStoreIsNotAskedEverySecond() {
        beIn(HOME);
        int asked = store.asked;
        beIn(HOME);
        beIn(HOME);

        assertThat(store.asked).isEqualTo(asked);
    }

    private void start(Optional<ReturnStore> found) {
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return capability == ReturnStore.class ? found.map(capability::cast) : Optional.empty();
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, null);
        points.setup(context);
        points.start(context);
    }

    private void beIn(Spot spot) {
        ana.head = spot;
        turns.forEach(turn -> turn.accept(ana));
    }

    private void leaveServer() {
        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
    }

    private static PlaceSheet place(String id) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                id,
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
                false,
                List.of());
    }

    private static final class Store implements ReturnStore {

        private final Map<PlayerId, Spot> saved = new HashMap<>();
        private boolean works = true;
        private int asked;

        @Override
        public Optional<Spot> find(PlayerId player) {
            asked++;
            return Optional.ofNullable(saved.get(player));
        }

        @Override
        public boolean save(PlayerId player, Spot point) {
            if (works) {
                saved.put(player, point);
            }
            return works;
        }

        @Override
        public void erase(PlayerId player) {
            asked++;
            saved.remove(player);
        }
    }
}
