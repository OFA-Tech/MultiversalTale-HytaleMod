package net.ofatech.multiversaltale.domain.model.space;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import org.junit.jupiter.api.Test;

class DriftTest {

    private static final Drift STILL = new Drift(new Vec(5, 5, 5), Vec.ZERO);

    @Test
    void onePushAddsHalfABlockPerSecondWhereThePlayerLooks() {
        assertThat(STILL.pushed(new Vec(0, 0, 3)).speed()).isEqualTo(new Vec(0, 0, 0.5));
    }

    @Test
    void neverGoesFasterThanTheTopSpeed() {
        Drift fast = new Drift(Vec.ZERO, new Vec(20, 0, 0));

        assertThat(fast.pushed(new Vec(1, 0, 0)).speed().length()).isCloseTo(20, within(1e-9));
        assertThat(fast.pushed(new Vec(0, 1, 0)).speed().length()).isCloseTo(20, within(1e-9));
    }

    @Test
    void pushingFromRestStopsAtTwentyAndNoFurther() {
        Drift drift = STILL;
        for (int push = 0; push < 39; push++) {
            drift = drift.pushed(new Vec(1, 0, 0));
        }
        assertThat(drift.speed().length()).isCloseTo(19.5, within(1e-9));

        drift = drift.pushed(new Vec(1, 0, 0)).pushed(new Vec(1, 0, 0)).pushed(new Vec(1, 0, 0));

        assertThat(drift.speed().length()).isCloseTo(20, within(1e-9));
    }

    @Test
    void aPushNeverTakesAwaySpeedGainedElsewhere() {
        Drift thrown = new Drift(Vec.ZERO, new Vec(40, 0, 0));

        assertThat(thrown.pushed(new Vec(1, 0, 0)).speed().length()).isCloseTo(40, within(1e-9));
        assertThat(thrown.pushed(new Vec(0, 1, 0)).speed().length()).isCloseTo(40, within(1e-9));
        assertThat(thrown.pushed(new Vec(0, 1, 0)).speed().y()).isCloseTo(0.5, within(0.001));
        assertThat(thrown.pushed(new Vec(-1, 0, 0)).speed().length()).isCloseTo(39.5, within(1e-9));
    }

    @Test
    void brakingSlowsDownAndEndsAtAStop() {
        assertThat(new Drift(Vec.ZERO, new Vec(0, -2, 0)).braked().speed()).isEqualTo(new Vec(0, -1.5, 0));
        assertThat(new Drift(Vec.ZERO, new Vec(0.2, 0, 0)).braked().speed()).isEqualTo(Vec.ZERO);
        assertThat(STILL.braked().speed()).isEqualTo(Vec.ZERO);
    }

    @Test
    void aFullBasicSuitHasSixtyPushes() {
        Suit suit = Suit.basic(Suit.BASIC_GAS);
        int pushes = 0;
        while (suit.canPush()) {
            suit = suit.afterPush();
            pushes++;
        }

        assertThat(pushes).isEqualTo(60);
        assertThat(suit.gas()).isZero();
    }

    @Test
    void aSuitFillsInAMinuteAndNeverAboveFull() {
        assertThat(Suit.basic(0).refilled(60).gas()).isEqualTo(Suit.BASIC_GAS);
        assertThat(Suit.basic(595).refilled(1).gas()).isEqualTo(Suit.BASIC_GAS);
    }

    @Test
    void aSuitWithTooLittleGasCannotPush() {
        assertThat(Suit.basic(9.9).canPush()).isFalse();
        assertThat(Suit.NONE.canPush()).isFalse();
    }

    @Test
    void breathingNeverTakesGasBelowZero() {
        assertThat(Suit.basic(10).afterBreathing(4).gas()).isEqualTo(6);
        assertThat(Suit.basic(1).afterBreathing(4).gas()).isZero();
    }
}
