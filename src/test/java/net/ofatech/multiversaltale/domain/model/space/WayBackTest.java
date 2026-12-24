package net.ofatech.multiversaltale.domain.model.space;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WayBackTest {

    private static final Optional<Vec> HOME = Optional.of(Vec.ZERO);
    private static final Vec AWAY = new Vec(100, 0, 0);
    private static final Drift STILL = new Drift(AWAY, Vec.ZERO);

    /** 100 blocks at v blocks/s: 2v pushes to start, 2v to stop, 10 s of gas each, and 100/v s of breathing. */
    @Test
    void hangingStillHasARealAnswer() {
        WayBack way = WayBack.of(STILL, HOME, List.of(), 600);

        // 1.5 blocks/s: 6 pushes and 66.7 s. Faster and slower both cost more.
        assertThat(way.gasNeeded()).isCloseTo(60 + 100 / 1.5, within(1e-6));
        assertThat(way.answer()).isEqualTo(WayBack.Answer.ENOUGH);
    }

    @Test
    void movingAwayCostsMoreThanHangingStillAndMovingCloserLess() {
        double still = needed(Vec.ZERO, List.of());

        assertThat(needed(new Vec(3, 0, 0), List.of())).isGreaterThan(still).isFinite();
        assertThat(needed(new Vec(-1.5, 0, 0), List.of())).isLessThan(still);
    }

    @Test
    void driftingSidewaysHasToBeTurnedToo() {
        assertThat(needed(new Vec(0, 4, 0), List.of())).isGreaterThan(needed(Vec.ZERO, List.of()));
    }

    @Test
    void theSmallestGasThatIsEnough() {
        double needed = needed(Vec.ZERO, List.of());

        assertThat(WayBack.of(STILL, HOME, List.of(), needed).answer()).isEqualTo(WayBack.Answer.ENOUGH);
        assertThat(WayBack.of(STILL, HOME, List.of(), needed - 0.1).answer()).isEqualTo(WayBack.Answer.NOT_ENOUGH);
    }

    @Test
    void aBodyNearTheWayMakesItDearer() {
        List<Pull> beside = List.of(new Pull(new Vec(50, 100, 0), 64, 1.62));
        List<Pull> farAway = List.of(new Pull(new Vec(0, 5000, 0), 64, 1.62));

        assertThat(needed(Vec.ZERO, beside)).isGreaterThan(needed(Vec.ZERO, List.of()) + 100);
        assertThat(needed(Vec.ZERO, farAway)).isEqualTo(needed(Vec.ZERO, List.of()));
    }

    @Test
    void aBodyInTheWayIsSaidInsteadOfANumber() {
        Drift behind = new Drift(new Vec(300, 0, 0), Vec.ZERO);

        assertThat(WayBack.of(behind, HOME, List.of(new Pull(new Vec(150, 10, 0), 64, 1.62)), 600)
                        .answer())
                .isEqualTo(WayBack.Answer.BLOCKED);
        assertThat(WayBack.of(behind, HOME, List.of(new Pull(new Vec(450, 0, 0), 64, 1.62)), 600)
                        .answer())
                .isNotEqualTo(WayBack.Answer.BLOCKED);
    }

    @Test
    void withNothingToGetBackToThereIsNoAnswerToGive() {
        assertThat(WayBack.of(STILL, Optional.empty(), List.of(), 600).answer()).isEqualTo(WayBack.Answer.NO_HOME);
        assertThat(WayBack.asksFirst(STILL, STILL.pushed(AWAY), Optional.empty(), List.of(), 600))
                .isFalse();
    }

    @Test
    void alreadyBackOnlyNeedsToStop() {
        assertThat(WayBack.of(new Drift(Vec.ZERO, new Vec(1, 0, 0)), HOME, List.of(), 600)
                        .gasNeeded())
                .isEqualTo(20);
    }

    @Test
    void aPushThatSpendsTheWayBackAsksFirst() {
        double needed = needed(Vec.ZERO, List.of());
        Drift away = STILL.pushed(new Vec(1, 0, 0));

        assertThat(WayBack.asksFirst(STILL, away, HOME, List.of(), 600)).isFalse();
        assertThat(WayBack.asksFirst(STILL, away, HOME, List.of(), needed)).isTrue();
    }

    @Test
    void theGasOfThePushItselfCounts() {
        Drift away = STILL.pushed(new Vec(1, 0, 0));
        double neededAfter = needed(away.speed(), List.of());

        assertThat(WayBack.asksFirst(STILL, away, HOME, List.of(), neededAfter + 5))
                .isTrue();
        assertThat(WayBack.asksFirst(STILL, away, HOME, List.of(), neededAfter + 10))
                .isFalse();
    }

    @Test
    void aPushTowardsHomeDoesNotAsk() {
        assertThat(WayBack.asksFirst(
                        STILL, STILL.pushed(new Vec(-1, 0, 0)), HOME, List.of(), needed(Vec.ZERO, List.of())))
                .isFalse();
    }

    @Test
    void whoCannotGetBackAnyMoreIsNotAskedAgainAndAgain() {
        assertThat(WayBack.asksFirst(STILL, STILL.pushed(AWAY), HOME, List.of(), 20))
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.5, 1.5, 7, 40, 200})
    void someoneWhoFollowsTheAdviceArrivesWithinIt(double distance) {
        Drift drift = new Drift(new Vec(0, distance, 0), new Vec(0, 1, 0));
        double needed = WayBack.of(drift, HOME, List.of(), 600).gasNeeded();

        double best = Double.POSITIVE_INFINITY;
        for (int pushes = 1; pushes <= 40; pushes++) {
            Drift now = drift;
            for (int i = 0; i < pushes + 2; i++) {
                now = now.pushed(new Vec(0, -1, 0));
            }
            int stops = 0;
            double seconds = distance / now.speed().length();
            while (now.speed().length() > 1e-9) {
                now = now.braked();
                stops++;
            }
            best = Math.min(best, (pushes + 2 + stops) * 10 + seconds);
        }

        assertThat(needed).isCloseTo(best, within(1e-6));
    }

    private static double needed(Vec speed, List<Pull> pulls) {
        return WayBack.of(new Drift(AWAY, speed), HOME, pulls, 600).gasNeeded();
    }
}
