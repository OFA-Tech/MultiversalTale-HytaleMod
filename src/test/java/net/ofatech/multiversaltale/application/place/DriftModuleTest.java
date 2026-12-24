package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.FloatingBody;
import org.junit.jupiter.api.Test;

class DriftModuleTest {

    private static final double TICK = 1 / 30.0;

    private final Body body = new Body();
    private Floating.Turn turn;

    DriftModuleTest() {
        Places places = new Places(
                () -> new PlaceCatalog(List.of(place("test:space", true), place("test:moon", false)), List.of()));
        new DriftModule(places, everyTick -> turn = everyTick).setup(null);
    }

    @Test
    void leavingTheGroundInSpaceKeepsTheSpeed() {
        body.ownSpeed = new Vec(3, 1, 0);

        ticks(90);

        assertThat(body.moving).isEqualTo(new Vec(3, 1, 0));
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

    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            turn.take(body, TICK);
            if (body.moving != null) {
                body.position = body.position.plus(body.moving.times(TICK));
            }
        }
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

    private static final class Body implements FloatingBody {

        private final PlayerId player = PlayerId.of(UUID.randomUUID());
        private String world = "test_space";
        private Vec position = Vec.ZERO;
        private Vec ownSpeed = Vec.ZERO;
        private Vec hit = Vec.ZERO;
        private boolean canFloat = true;
        private Vec moving;
        private int stops;

        @Override
        public PlayerId player() {
            return player;
        }

        @Override
        public Spot feet() {
            return new Spot(world, position.x(), position.y(), position.z());
        }

        @Override
        public boolean canFloat() {
            return canFloat;
        }

        @Override
        public Vec ownSpeed() {
            return ownSpeed;
        }

        @Override
        public Vec withHits(Vec speed) {
            return speed.plus(hit);
        }

        @Override
        public void move(Vec speed) {
            moving = speed;
        }

        @Override
        public void stop() {
            moving = null;
            stops++;
        }
    }
}
