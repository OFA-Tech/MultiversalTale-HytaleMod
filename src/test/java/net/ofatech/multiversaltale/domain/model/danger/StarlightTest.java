package net.ofatech.multiversaltale.domain.model.danger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.Map;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StarlightTest {

    private static final Exposure NOTHING = new Exposure(Map.of());

    @ParameterizedTest
    @CsvSource({
        "0, true, 1, 0",
        "1361, true, 1, 0",
        "1361, false, 1, 0",
        "3999, true, 1, 0",
        "3999, false, 1, 0",
        "4000, true, 0, 0",
        "4000, false, 0, 0",
        "8999, true, 0, 0",
        "9000, true, 0, 0",
        "9001, true, 0, 0.000111111111",
        "13500, true, 0, 0.5",
        "17999, true, 0, 0.999888888889",
        "18000, true, 0, 1",
        "18001, true, 0, 1",
        "18000, false, 0, 0"
    })
    void theStrengthOfTheStarDecides(double light, boolean inSun, double cold, double heat) {
        Exposure here = NOTHING.lit(Starlight.DEFAULT, light, inSun ? light : 0);

        assertThat(here.strength(Danger.COLD)).isCloseTo(cold, within(1e-9));
        assertThat(here.strength(Danger.HEAT)).isCloseTo(heat, within(1e-9));
        assertThat(here.starHeat()).isEqualTo(heat > 0);
    }

    @Test
    void thereIsNoJumpFromColdToHeatAcrossTheBand() {
        double before = 0;
        for (int light = 0; light <= 20_000; light++) {
            Exposure here = NOTHING.lit(Starlight.DEFAULT, light, light);
            double heat = here.strength(Danger.HEAT);
            assertThat(here.strength(Danger.COLD) > 0 && heat > 0).isFalse();
            assertThat(heat - before).isBetween(0.0, 1.0 / 8999);
            before = heat;
        }
    }

    @Test
    void anAdminsBordersAreUsed() {
        Exposure here = NOTHING.lit(new Starlight(100, 100, 200), 150, 150);

        assertThat(here.strength(Danger.HEAT)).isCloseTo(0.5, within(1e-9));
    }

    @ParameterizedTest
    @CsvSource({"9000, 4000, 18000", "4000, 9000, 9000", "4000, 20000, 18000", "0, 9000, 18000"})
    void bordersInTheWrongOrderAreRefused(double cold, double heat, double full) {
        assertThatThrownBy(() -> new Starlight(cold, heat, full))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("starlight needs 0 < cold <= heat < full");
    }
}
