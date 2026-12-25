package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SkyEventKindTest {

    @Test
    void anEventWithoutAKindSaysSoWithAnEmptyOne() {
        assertThatThrownBy(() -> new SkyEvent(
                        "test:a",
                        "a",
                        SkyMoment.NIGHT,
                        1,
                        Set.of(SkyEvent.MAIN_WORLD),
                        0,
                        Optional.empty(),
                        0,
                        true,
                        null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("kind");
    }
}
