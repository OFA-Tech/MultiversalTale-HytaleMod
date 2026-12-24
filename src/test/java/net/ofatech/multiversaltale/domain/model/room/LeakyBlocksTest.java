package net.ofatech.multiversaltale.domain.model.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LeakyBlocksTest {

    private final LeakyBlocks blocks = new LeakyBlocks(Set.of("My_Mod_Net"));

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Wood_Redwood_Fence",
                "Wood_Redwood_Fence_Gate",
                "Deco_Iron_Bars",
                "Metal_Goblin_Iron_Bars_Corner",
                "Deco_Trork_Cage",
                "Furniture_Village_Ladder",
                "Plant_Leaves_Oak",
                "Soil_Leaves_Full"
            })
    void airPassesFencesBarsCagesLaddersAndLeaves(String block) {
        assertThat(blocks.leaks(block)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Rock_Stone_Brick_Wall", "Wood_Redwood_Door", "Metal_Iron_Barsteel", "Rock_Stone", "Empty"})
    void otherBlocksGoByTheirShape(String block) {
        assertThat(blocks.leaks(block)).isFalse();
    }

    @Test
    void addedBlocksLeakAndOnlyThose() {
        assertThat(blocks.leaks("My_Mod_Net")).isTrue();
        assertThat(blocks.leaks("My_Mod_Netting")).isFalse();
    }
}
