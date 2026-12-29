package net.ofatech.multiversaltale.domain.model.space;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StarColoursTest {

    /** 500 K is below what a colour can be worked out for, and takes the coolest one. */
    @ParameterizedTest
    @CsvSource({"500, Orange", "2000, Orange", "3500, Yellow", "5772, Cream", "7000, White", "30000, Blue"})
    void aStarTakesTheGradientNearestTheColourOfItsHeat(double kelvin, String gradient) {
        assertThat(StarColours.gradient(kelvin)).isEqualTo(gradient);
    }
}
