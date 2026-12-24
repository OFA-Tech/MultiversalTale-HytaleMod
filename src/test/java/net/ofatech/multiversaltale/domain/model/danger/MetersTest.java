package net.ofatech.multiversaltale.domain.model.danger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Map;
import net.ofatech.multiversaltale.fakes.OurDanger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.converter.ConvertWith;
import org.junit.jupiter.params.provider.CsvSource;

class MetersTest {

    @ParameterizedTest
    @CsvSource({"PRESSURE, 10", "COLD, 60", "HEAT, 60", "RADIATION, 600"})
    void aHumanMeterIsFullAfterItsTime(@ConvertWith(OurDanger.class) Danger danger, int seconds) {
        assertThat(exposed(danger, 1, seconds - 1).of(danger)).isLessThan(1);
        assertThat(exposed(danger, 1, seconds).of(danger)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"PRESSURE, 2.5", "COLD, 15", "HEAT, 15", "RADIATION, 150"})
    void aMeterEmptiesTwiceAsFastAsAHumansFills(@ConvertWith(OurDanger.class) Danger danger, double secondsToHalf) {
        Meters full = exposed(danger, 1, 600);

        assertThat(full.after(Danger.OURS, Map.of(), secondsToHalf).meters().of(danger))
                .isCloseTo(0.5, within(1e-9));
    }

    @Test
    void aMeterNeverLeavesItsRange() {
        assertThat(exposed(Danger.COLD, 10, 1000).of(Danger.COLD)).isEqualTo(1);
        assertThat(Meters.EMPTY.after(Danger.OURS, Map.of(), 1000).meters().of(Danger.COLD))
                .isZero();
    }

    @Test
    void harmStartsOnlyOnceTheMeterIsFull() {
        assertThat(Meters.EMPTY.after(Danger.OURS, Map.of(Danger.COLD, 1.0), 60).harm())
                .isEmpty();
        assertThat(Meters.EMPTY
                        .after(Danger.OURS, Map.of(Danger.COLD, 1.0), 61)
                        .harm()
                        .get(Danger.COLD))
                .isCloseTo(0.02, within(1e-9));
    }

    @Test
    void harmGrowsWithTheSameFactorsAsTheMeter() {
        Meters full = exposed(Danger.COLD, 1, 60);

        assertThat(full.after(Danger.OURS, Map.of(Danger.COLD, 2.0), 1).harm().get(Danger.COLD))
                .isCloseTo(0.04, within(1e-9));
    }

    @Test
    void harmEndsWithTheExposure() {
        assertThat(exposed(Danger.COLD, 1, 60).after(Danger.OURS, Map.of(), 1).harm())
                .isEmpty();
    }

    @Test
    void radiationMakesSickInsteadOfTakingHealth() {
        Meters full = exposed(Danger.RADIATION, 1, 600);

        assertThat(full.after(Danger.OURS, Map.of(Danger.RADIATION, 1.0), 10).harm())
                .isEmpty();
        assertThat(full.stage(Danger.RADIATION)).isEqualTo(Stage.HARM);
    }

    @Test
    void theSunRemovesFrostBeforeItBurns() {
        Meters frozen = exposed(Danger.COLD, 1, 30);

        Meters thawing = frozen.after(Danger.OURS, Map.of(Danger.HEAT, 1.0), 5).meters();
        Meters burning = frozen.after(Danger.OURS, Map.of(Danger.HEAT, 1.0), 15).meters();

        assertThat(thawing.of(Danger.COLD)).isBetween(0.01, 0.49);
        assertThat(thawing.of(Danger.HEAT)).isZero();
        assertThat(burning.of(Danger.COLD)).isZero();
        assertThat(burning.of(Danger.HEAT)).isCloseTo(5 / 60.0, within(1e-9));
    }

    @Test
    void coldAndHeatAtOnceOnlyLeaveTheDifference() {
        Meters both = Meters.EMPTY
                .after(Danger.OURS, Map.of(Danger.COLD, 1.0, Danger.HEAT, 1.5), 60)
                .meters();

        assertThat(both.of(Danger.COLD)).isZero();
        assertThat(both.of(Danger.HEAT)).isCloseTo(0.5, within(1e-9));
    }

    @Test
    void passesOutAtFullPressureMeterAndWakesUpAtHalf() {
        Meters out = exposed(Danger.PRESSURE, 1, 10);

        assertThat(exposed(Danger.PRESSURE, 1, 9).passedOut()).isFalse();
        assertThat(out.passedOut()).isTrue();
        assertThat(out.after(Danger.OURS, Map.of(), 2).meters().passedOut()).isTrue();
        assertThat(out.after(Danger.OURS, Map.of(), 2.5).meters().passedOut()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
        "PRESSURE, 0, NONE",
        "PRESSURE, 1, FIRST_SIGN",
        "PRESSURE, 9, FIRST_SIGN",
        "PRESSURE, 10, HARM",
        "COLD, 4, NONE",
        "COLD, 5, FIRST_SIGN",
        "COLD, 45, SOON",
        "COLD, 60, HARM",
        "HEAT, 5, FIRST_SIGN",
        "RADIATION, 59, NONE",
        "RADIATION, 60, FIRST_SIGN",
        "RADIATION, 450, SOON",
        "RADIATION, 600, HARM"
    })
    void theStageTellsWhichWarningIsDue(@ConvertWith(OurDanger.class) Danger danger, int seconds, Stage expected) {
        assertThat(exposed(danger, 1, seconds).stage(danger)).isEqualTo(expected);
    }

    @Test
    void theLengthOfAStepDoesNotChangeTheResult() {
        Map<Danger, Double> factors = Map.of(Danger.COLD, 0.7, Danger.PRESSURE, 1.3);
        Meters.Step once = Meters.EMPTY.after(Danger.OURS, factors, 100);

        Meters meters = Meters.EMPTY;
        double harm = 0;
        for (int i = 0; i < 1000; i++) {
            Meters.Step step = meters.after(Danger.OURS, factors, 0.1);
            meters = step.meters();
            harm += step.harm().values().stream()
                    .mapToDouble(Double::doubleValue)
                    .sum();
        }

        assertThat(meters).isEqualTo(once.meters());
        assertThat(harm)
                .isCloseTo(
                        once.harm().values().stream()
                                .mapToDouble(Double::doubleValue)
                                .sum(),
                        within(1e-6));
    }

    /** One second at a time, as the game does it. */
    private static Meters exposed(Danger danger, double factor, int seconds) {
        Meters meters = Meters.EMPTY;
        for (int i = 0; i < seconds; i++) {
            meters = meters.after(Danger.OURS, Map.of(danger, factor), 1).meters();
        }
        return meters;
    }
}
