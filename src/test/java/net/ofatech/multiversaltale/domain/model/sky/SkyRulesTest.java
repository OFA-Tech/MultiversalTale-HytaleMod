package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.OptionalInt;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import org.junit.jupiter.api.Test;

class SkyRulesTest {

    private static final OptionalInt YEAR = OptionalInt.of(18);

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
