package net.ofatech.multiversaltale.domain.model.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class PlaceRulesTest {

    /** Hytale 0.8.3: the fixed pull, and JumpForce, landing limit and day length of its default files. */
    private static final double PULL = 32;

    private static final double JUMP = 11.8;
    private static final double LANDING = 21;
    private static final double DAY_SECONDS = 1728 + 1152;

    private static final Fact<Double> MOON_GRAVITY = known(1.62);
    private static final Fact<Double> MOON_DAY = known(29.53);

    @Test
    void aMoonJumpReachesTheRealHeight() {
        double speed =
                JUMP * PlaceRules.of(MOON_GRAVITY, MOON_DAY, Realism.BALANCED).speedScale();

        assertThat(speed * speed / (2 * PULL)).isCloseTo(13.2, within(0.05));
    }

    @Test
    void theLandingLimitCoversAFullJump() {
        double scale = PlaceRules.of(MOON_GRAVITY, MOON_DAY, Realism.BALANCED).speedScale();

        assertThat(LANDING * scale).isCloseTo(51.7, within(0.05)).isGreaterThan(JUMP * scale);
    }

    @Test
    void gravityIsTheRealNumberOnBalancedToo() {
        assertThat(PlaceRules.of(MOON_GRAVITY, MOON_DAY, Realism.REAL).speedScale())
                .isEqualTo(
                        PlaceRules.of(MOON_GRAVITY, MOON_DAY, Realism.BALANCED).speedScale());
    }

    @Test
    void aRealMoonDayLastsAlmostADay() {
        assertThat(hours(Realism.REAL)).isCloseTo(23.6, within(0.05));
    }

    @Test
    void aBalancedMoonDayLastsAFewHours() {
        assertThat(hours(Realism.BALANCED)).isCloseTo(4.35, within(0.01));
    }

    @Test
    void marsJumpsAndDaysFollowItsGravityAndDay() {
        for (Realism realism : new Realism[] {Realism.BALANCED, Realism.REAL}) {
            PlaceRules mars = PlaceRules.of(known(3.73), known(1.0275), realism);
            double speed = JUMP * mars.speedScale();

            assertThat(speed * speed / (2 * PULL)).isCloseTo(5.72, within(0.05));
            assertThat(DAY_SECONDS * mars.dayScale() / 60).isBetween(48.0, 50.0);
        }
    }

    @Test
    void noJumpGoesAbove20Blocks() {
        PlaceRules tiny = PlaceRules.of(known(0.11), known(1), Realism.BALANCED);
        double speed = JUMP * tiny.speedScale();

        assertThat(speed * speed / (2 * PULL)).isCloseTo(20, within(0.05));
    }

    @Test
    void offKeepsHytalesOwnNumbers() {
        assertThat(PlaceRules.of(MOON_GRAVITY, MOON_DAY, Realism.OFF)).isEqualTo(new PlaceRules(1, 1));
    }

    @Test
    void unknownKeepsHytalesOwnNumbers() {
        assertThat(PlaceRules.of(new Fact.Unknown<>("?"), new Fact.Unknown<>("?"), Realism.REAL))
                .isEqualTo(new PlaceRules(1, 1));
    }

    private static double hours(Realism realism) {
        return DAY_SECONDS * PlaceRules.of(MOON_GRAVITY, MOON_DAY, realism).dayScale() / 3600;
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }
}
