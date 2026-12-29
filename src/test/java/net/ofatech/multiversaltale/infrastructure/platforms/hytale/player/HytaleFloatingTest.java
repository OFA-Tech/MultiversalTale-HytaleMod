package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import org.junit.jupiter.api.Test;

class HytaleFloatingTest {

    private static final double TICK = 1 / 30.0;

    private final Velocity velocity = new Velocity();

    @Test
    void theSpeedIsSetWithoutAConfigAndAQuarterTickOfPullAdded() {
        HytaleFloating.send(velocity, new Vec(3, -2, 1), TICK);

        assertThat(velocity.getInstructions()).singleElement().satisfies(sent -> {
            assertThat(sent.getType()).isEqualTo(ChangeVelocityType.Set);
            assertThat(sent.getConfig()).isNull();
            assertThat(sent.getVelocity().x()).isEqualTo(3);
            assertThat(sent.getVelocity().y()).isCloseTo(-2 + 32 * TICK / 4, within(1e-12));
            assertThat(sent.getVelocity().z()).isEqualTo(1);
        });
    }

    @Test
    void atRestAPlayerEndsEveryTickWhereTheyBeganIt() {
        assertThat(movedInOneTick(Vec.ZERO).y()).isCloseTo(0, within(1e-12));
    }

    @Test
    void aChosenDriftSpeedIsKept() {
        Vec moved = movedInOneTick(new Vec(3, -2, 1));

        assertThat(moved.x()).isCloseTo(3 * TICK, within(1e-12));
        assertThat(moved.y()).isCloseTo(-2 * TICK, within(1e-12));
        assertThat(moved.z()).isCloseTo(TICK, within(1e-12));
    }

    /** The client as measured: two steps in a server tick, each moving first and then falling by its pull. */
    private Vec movedInOneTick(Vec speed) {
        HytaleFloating.send(velocity, speed, TICK);
        var sent = velocity.getInstructions().getFirst().getVelocity();
        double step = TICK / 2;
        double y = 0;
        double fall = sent.y();
        for (int i = 0; i < 2; i++) {
            y += fall * step;
            fall -= 32 * step;
        }
        return new Vec(sent.x() * TICK, y, sent.z() * TICK);
    }
}
