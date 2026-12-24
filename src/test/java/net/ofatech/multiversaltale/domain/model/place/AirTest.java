package net.ofatech.multiversaltale.domain.model.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AirTest {

    private static final double SEA_LEVEL = 101_325;

    @Test
    void theMoonCannotBeBreathedThoughItsMixIsUnknown() {
        assertThat(Air.of(known(3e-10), unknown())).isEqualTo(Air.NOT_BREATHABLE);
    }

    @Test
    void normalAirCanBeBreathed() {
        assertThat(Air.of(known(SEA_LEVEL), known(Map.of("N2", 0.78, "O2", 0.21))))
                .isEqualTo(Air.BREATHABLE);
    }

    @ParameterizedTest
    @CsvSource({"15900, NOT_BREATHABLE", "16000, BREATHABLE", "160000, BREATHABLE", "160100, NOT_BREATHABLE"})
    void theOxygenLimitsDecide(double pressure, Air expected) {
        assertThat(Air.of(known(pressure), known(Map.of("O2", 1.0)))).isEqualTo(expected);
    }

    @Test
    void anUnknownMixAtNormalPressureStaysUnknown() {
        assertThat(Air.of(known(SEA_LEVEL), unknown())).isEqualTo(Air.UNKNOWN);
    }

    @Test
    void anUnknownPressureStaysUnknown() {
        assertThat(Air.of(unknown(), known(Map.of("O2", 0.21)))).isEqualTo(Air.UNKNOWN);
    }

    @Test
    void nothingKnownStaysUnknown() {
        assertThat(Air.of(unknown(), unknown())).isEqualTo(Air.UNKNOWN);
    }

    @Test
    void aFullMixWithoutOxygenCannotBeBreathedAtAnyPressure() {
        assertThat(Air.of(unknown(), known(Map.of("CO2", 1.0)))).isEqualTo(Air.NOT_BREATHABLE);
    }

    @Test
    void oxygenThatIsNotListedCanOnlyBeInTheRestOfTheMix() {
        assertThat(Air.of(known(SEA_LEVEL), known(Map.of("N2", 0.7)))).isEqualTo(Air.UNKNOWN);
        assertThat(Air.of(known(SEA_LEVEL), known(Map.of("N2", 0.9)))).isEqualTo(Air.NOT_BREATHABLE);
    }

    private static <T> Fact<T> known(T value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    private static <T> Fact<T> unknown() {
        return new Fact.Unknown<>("?");
    }
}
