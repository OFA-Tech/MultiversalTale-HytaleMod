package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Hytale 0.8.3's real water fluid ids, still and flowing, read from Assets.zip Server/Item/Block/Fluids/. */
class HytaleFluidsTest {

    @Test
    void allFiveWaterIdsAreWater() {
        assertThat(HytaleFluids.isWater("Water_Source")).isTrue();
        assertThat(HytaleFluids.isWater("Water")).isTrue();
        assertThat(HytaleFluids.isWater("Water_Finite")).isTrue();
        assertThat(HytaleFluids.isWater("Water_NoRegen")).isTrue();
        assertThat(HytaleFluids.isWater("Water_Source_NoRegen")).isTrue();
    }

    @Test
    void otherFluidsAreNotWater() {
        assertThat(HytaleFluids.isWater("Lava_Source")).isFalse();
        assertThat(HytaleFluids.isWater("Lava")).isFalse();
        assertThat(HytaleFluids.isWater("Fire")).isFalse();
        assertThat(HytaleFluids.isWater("Poison_Source")).isFalse();
        assertThat(HytaleFluids.isWater("Poison")).isFalse();
        assertThat(HytaleFluids.isWater("Slime_Source")).isFalse();
        assertThat(HytaleFluids.isWater("Slime")).isFalse();
        assertThat(HytaleFluids.isWater("Tar_Source")).isFalse();
        assertThat(HytaleFluids.isWater("Tar")).isFalse();
    }

    @Test
    void emptyAndUnknownAreNotWater() {
        assertThat(HytaleFluids.isWater("")).isFalse();
        assertThat(HytaleFluids.isWater("not_a_fluid")).isFalse();
        assertThat(HytaleFluids.isWater(null)).isFalse();
    }

    @Test
    void neverMatchesPartOfAName() {
        assertThat(HytaleFluids.isWater("Water_Source_X")).isFalse();
        assertThat(HytaleFluids.isWater("X_Water_Source")).isFalse();
        assertThat(HytaleFluids.isWater("MyWater")).isFalse();
    }
}
