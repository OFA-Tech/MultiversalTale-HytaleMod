package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import net.ofatech.sciencecore.domain.science.Constants;
import net.ofatech.sciencecore.domain.science.Unit;
import org.junit.jupiter.api.Test;

/** The real month comes from ScienceCore now; its value must not change. */
class MonthTest {

    @Test
    void realMonthIs29Dot53Days() {
        double days = Month.REAL.days();
        assertThat(days).isCloseTo(29.53, within(1e-9));
        // The constant is 29.53 * 86_400 s converted back: report any last-digit difference.
        double roundTrip = Unit.DAY.fromSi(Constants.MOON_MONTH);
        assertThat(roundTrip).as("MOON_MONTH / DAY").isCloseTo(29.53, within(1e-9));
    }
}
