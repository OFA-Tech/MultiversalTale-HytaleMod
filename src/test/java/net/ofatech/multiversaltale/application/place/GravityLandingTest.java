package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.multiversaltale.domain.model.space.GravityLanding;
import org.junit.jupiter.api.Test;

class GravityLandingTest {
    @Test
    void firstFallDamageOnlyAndHarmlessLandingsAlsoSpendProtection() {
        var landing = new GravityLanding();
        landing.braked();
        assertThat(landing.filterFall()).isTrue();
        assertThat(landing.filterFall()).isFalse();
        landing.landed();
        landing.braked();
        landing.landed();
        assertThat(landing.filterFall()).isFalse();
    }
}
