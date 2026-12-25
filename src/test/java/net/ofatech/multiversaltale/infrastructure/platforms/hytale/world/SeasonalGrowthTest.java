package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.SeasonalGrowth.Step;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SeasonalGrowthTest {

    private final RecordingLog log = new RecordingLog();
    private final SeasonalGrowth growth = new SeasonalGrowth(log);

    @Test
    void theSeasonMultipliesHytalesNumber() {
        assertThat(growth.of(2, () -> 1.5)).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, 0, -1})
    void aSeasonThatGrowthCannotUseLeavesHytalesNumber(double season) {
        assertThat(growth.of(2, () -> season)).isEqualTo(2);
    }

    @Test
    void ourPartFailingLeavesHytalesNumberAndIsLoggedOnce() {
        for (int i = 0; i < 3; i++) {
            assertThat(growth.of(2, () -> {
                        throw new IllegalStateException("boom");
                    }))
                    .isEqualTo(2);
        }
        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);
    }

    @Test
    void whenOurRuleIsLoadedAgain() {
        // active, ours is the active one, what ours wraps, what lies under our pack
        assertThat(SeasonalGrowth.step("light", false, null, "light")).isEqualTo(Step.LOAD);
        assertThat(SeasonalGrowth.step("ours", true, "light", "light")).isEqualTo(Step.KEEP);
        assertThat(SeasonalGrowth.step("ours", true, "light", "edited")).isEqualTo(Step.LOAD);
        assertThat(SeasonalGrowth.step("ours", true, "light", null)).isEqualTo(Step.TAKE_OUT);
        assertThat(SeasonalGrowth.step("theirs", false, null, "light")).isEqualTo(Step.TAKE_OUT_AND_LOAD);
        assertThat(SeasonalGrowth.step("theirs", false, null, null)).isEqualTo(Step.TAKE_OUT_AND_LOAD);
        assertThat(SeasonalGrowth.step(null, false, null, null)).isEqualTo(Step.KEEP);
    }

    @ParameterizedTest
    @ValueSource(classes = {AssertionError.class, StackOverflowError.class, NoClassDefFoundError.class})
    void anErrorFromOtherModsCodeLeavesHytalesNumber(Class<? extends Error> type) throws Exception {
        Error error = type.getDeclaredConstructor().newInstance();

        assertThat(growth.of(2, () -> {
                    throw error;
                }))
                .isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"100, 10", "0.01, 0.2", "5, 10", "0.1, 0.2"})
    void theFactorStaysWithinItsLimits(double season, double grown) {
        assertThat(growth.of(2, () -> season)).isEqualTo(grown);
    }
}
