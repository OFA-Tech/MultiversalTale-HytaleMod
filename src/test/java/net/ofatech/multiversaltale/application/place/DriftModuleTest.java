package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakePlayerKeep;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class DriftModuleTest {

    private static final double TICK = 1 / 30.0;

    private final FakeFloatingBody body = new FakeFloatingBody(PlayerId.of(UUID.randomUUID()));
    private final DriftModule module;
    private final Places places;
    private Floating.Turn turn;
    private DriftModule restarted;

    DriftModuleTest() {
        places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space(), moon()), List.of()));
        module = new DriftModule(places, everyTick -> turn = everyTick, open());
        module.setup(null);
    }

    @Test
    void leavingTheGroundInSpaceKeepsTheSpeed() {
        body.ownSpeed = new Vec(3, 1, 0);

        ticks(90);

        assertThat(body.moving).isEqualTo(new Vec(3, 1, 0));
    }

    @Test
    void aRestartKeepsTheDriftSpeed() {
        FakePlayerKeep store = new FakePlayerKeep();
        restart(store);
        body.ownSpeed = new Vec(3, 1, 0);
        ticks(1);

        restart(store);
        body.ownSpeed = Vec.ZERO;
        ticks(1);

        assertThat(body.moving).isEqualTo(new Vec(3, 1, 0));
    }

    @Test
    void aTickNeverWritesTheSpeed() {
        FakePlayerKeep store = new FakePlayerKeep();
        restart(store);
        body.ownSpeed = new Vec(3, 1, 0);

        ticks(90);

        assertThat(store.writes).isZero();
        assertThat(store.flushes).isZero();
    }

    @Test
    void aSpeedThatEndedDoesNotComeBackAfterARestart() {
        FakePlayerKeep store = new FakePlayerKeep();
        restart(store);
        body.ownSpeed = new Vec(3, 1, 0);
        ticks(1);
        body.canFloat = false;
        ticks(1);

        restart(store);
        body.canFloat = true;
        body.ownSpeed = Vec.ZERO;
        ticks(1);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    private boolean mayLand = true;

    private OpenBodies open() {
        PlaceWorlds worlds = new PlaceWorlds(
                places, sheet -> CompletableFuture.completedFuture(null), new RecordingLog(), new FakeClock());
        return new OpenBodies(places, worlds, (who, node) -> mayLand);
    }

    @Test
    void anOpenBodyPullsADriftingPlayer() {
        body.position = new Vec(10_128, 0, 0);

        ticks(31);

        assertThat(body.moving.x()).isCloseTo(-1.62 / 4, within(0.02));
    }

    @Test
    void aBodyTheyMayNotLandOnDoesNotPull() {
        mayLand = false;
        body.position = new Vec(10_128, 0, 0);

        ticks(90);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    @Test
    void aFallFromRestIsNotTakenForSomethingInTheWay() {
        body.position = new Vec(9_936, 0, 0);
        double expected = 0;
        for (int i = 0; i < 61; i++) {
            ticks(1);
            body.position = body.position.plus(body.moving.times(1.0 / 30));
            expected = body.moving.x();
        }

        assertThat(expected).isGreaterThan(2.5);
    }

    /** A new module on the same disk. */
    private void restart(FakePlayerKeep store) {
        if (restarted != null) {
            restarted.saveKept();
        }
        DriftModule next = new DriftModule(places, everyTick -> turn = everyTick, open());
        next.setup(null);
        next.keepIn(store);
        restarted = next;
    }

    @Test
    void theSpeedIsReadOnlyOnceSoItCannotCreepUp() {
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(1);
        body.ownSpeed = new Vec(3, -9, 0);

        ticks(1);

        assertThat(body.moving).isEqualTo(new Vec(3, 0, 0));
    }

    @Test
    void aHitChangesTheSpeedForGood() {
        ticks(1);
        body.hit = new Vec(0, 0, 2);
        ticks(1);
        body.hit = Vec.ZERO;

        ticks(30);

        assertThat(body.moving).isEqualTo(new Vec(0, 0, 2));
    }

    @Test
    void standingOnSomethingEndsIt() {
        ticks(1);
        body.canFloat = false;

        ticks(1);

        assertThat(body.moving).isNull();
        assertThat(body.stops).isEqualTo(1);
    }

    @Test
    void anotherWorldEndsItAndTheOldSpeedIsForgotten() {
        body.ownSpeed = new Vec(3, 0, 0);
        ticks(1);
        body.world = "default";
        ticks(5);
        assertThat(body.moving).isNull();
        assertThat(body.stops).isEqualTo(1);

        body.world = "test_space";
        body.ownSpeed = Vec.ZERO;
        ticks(1);

        assertThat(body.moving).isEqualTo(Vec.ZERO);
    }

    @Test
    void nobodyFloatsWhereThingsFall() {
        body.world = "test_moon";
        ticks(1);
        body.world = "default";
        ticks(1);

        assertThat(body.moving).isNull();
        assertThat(body.stops).isZero();
    }

    @Test
    void theLastFootholdIsRememberedUntilThePlayerLeaves() {
        body.canFloat = false;
        body.standing = true;
        body.position = new Vec(1, 2, 3);
        ticks(1);
        body.canFloat = true;
        body.standing = false;
        body.position = new Vec(9, 9, 9);
        ticks(1);
        assertThat(module.home(body.player())).contains(new Vec(1, 2, 3));

        body.world = "default";
        ticks(1);
        body.world = "test_space";
        ticks(1);
        assertThat(module.home(body.player())).isEmpty();
    }

    @Test
    void steeringOnlyWorksWhileFloating() {
        module.steer(body.player(), new Vec(1, 0, 0));
        assertThat(module.drift(body.player())).isEmpty();

        ticks(1);
        module.steer(body.player(), new Vec(1, 0, 0));
        ticks(1);

        assertThat(body.moving).isEqualTo(new Vec(1, 0, 0));
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            turn.take(body, TICK);
            if (body.moving != null) {
                body.position = body.position.plus(body.moving.times(TICK));
            }
        }
    }

    private static PlaceSheet space() {
        PlaceSheet bare = place("test:space", true);
        return with(bare, bare.gravity(), List.of(new Body("test:moon", new Vec(10_000, 0, 0), 64)));
    }

    private static PlaceSheet moon() {
        return with(place("test:moon", false), new Fact.Known<>(1.62, "test", Optional.empty(), true), List.of());
    }

    private static PlaceSheet with(PlaceSheet bare, Fact<Double> gravity, List<Body> bodies) {
        return new PlaceSheet(
                bare.id(),
                bare.name(),
                bare.terrain(),
                bare.weather(),
                gravity,
                bare.pressure(),
                bare.air(),
                bare.temperatureMin(),
                bare.temperatureMax(),
                bare.dayLength(),
                bare.sunlight(),
                bare.radiation(),
                bare.floating(),
                bodies);
    }

    private static PlaceSheet place(String id, boolean floating) {
        Fact<Double> unknown = new Fact.Unknown<>("");
        return new PlaceSheet(
                id,
                id,
                "none",
                "sky",
                unknown,
                unknown,
                new Fact.Unknown<>(""),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                floating,
                List.of());
    }
}
