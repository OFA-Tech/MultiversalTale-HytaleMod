package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.OptionalInt;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SkyRulesTest {

    private static final OptionalInt YEAR = OptionalInt.of(18);

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 7, 365})
    void aYearOfAnotherLengthIsRefused(int days) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SkyRules(Month.FIVE, false, OptionalInt.of(days), EclipseRate.OFTEN))
                .withMessageContaining("shortYear");
    }

    @ParameterizedTest
    @CsvSource({
        "FIVE, true, OFTEN",
        "FIVE, false, REAL",
        "NINE, false, OFTEN",
        "NINE, true, RARE",
        "TWENTY_NINE, false, REAL",
        "TWENTY_NINE, true, OFTEN",
        "REAL, true, OFTEN"
    })
    void aCombinationThatNoSettingMakesIsRefused(Month month, boolean own, EclipseRate rate) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SkyRules(month, own, OptionalInt.empty(), rate));
    }

    @Test
    void theRealMonthHasNoShortYear() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SkyRules(Month.REAL, false, OptionalInt.of(18), EclipseRate.REAL));
    }

    @Test
    void likeTheRealWorldLeavesTheEclipsesToTheAngles() {
        assertThat(SkyRules.of(Realism.BALANCED, true, Month.TWENTY_NINE, YEAR))
                .contains(new SkyRules(Month.TWENTY_NINE, true, YEAR, EclipseRate.REAL));
    }

    @Test
    void theShortMonthHasEclipsesOften() {
        assertThat(SkyRules.of(Realism.BALANCED, true, Month.NINE, YEAR))
                .contains(new SkyRules(Month.NINE, true, YEAR, EclipseRate.OFTEN));
    }

    @Test
    void hytalesPicturesTakeFiveDaysAndKeepEclipsesAsRareOrOftenAsChosen() {
        assertThat(SkyRules.of(Realism.BALANCED, false, Month.TWENTY_NINE, YEAR))
                .contains(new SkyRules(Month.FIVE, false, YEAR, EclipseRate.RARE));
        assertThat(SkyRules.of(Realism.BALANCED, false, Month.NINE, YEAR))
                .contains(new SkyRules(Month.FIVE, false, YEAR, EclipseRate.OFTEN));
    }

    @Test
    void realIgnoresTheChoicesForBalanced() {
        assertThat(SkyRules.of(Realism.REAL, true, Month.NINE, YEAR))
                .contains(new SkyRules(Month.REAL, true, OptionalInt.empty(), EclipseRate.REAL));
        assertThat(SkyRules.of(Realism.REAL, false, Month.NINE, YEAR))
                .contains(new SkyRules(Month.REAL, false, OptionalInt.empty(), EclipseRate.REAL));
    }

    @Test
    void offLeavesTheSkyToHytale() {
        assertThat(SkyRules.of(Realism.OFF, true, Month.NINE, YEAR)).isEmpty();
    }
}
