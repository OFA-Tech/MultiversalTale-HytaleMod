package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Making the stacks and taking them needs Hytale's item assets, so only a server can show that. */
class HytalePurseTest {

    @Test
    void aMetalThatCostsNothingIsNotAskedFor() {
        assertThat(HytalePurse.bars(5, 3))
                .containsExactly(entry("Ingredient_Bar_Iron", 5), entry("Ingredient_Bar_Copper", 3));
        assertThat(HytalePurse.bars(0, 2)).containsExactly(entry("Ingredient_Bar_Copper", 2));
        assertThat(HytalePurse.bars(2, 0)).containsExactly(entry("Ingredient_Bar_Iron", 2));
    }

    @Test
    void aFreeStationIsPaidWithoutLookingInAnyBag() {
        assertThat(HytalePurse.bars(0, 0)).isEmpty();
        assertThat(HytalePurse.holds(null, List.of())).isTrue();
        assertThat(HytalePurse.pay(null, List.of())).isTrue();
    }
}
