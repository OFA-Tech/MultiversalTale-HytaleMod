package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.multiversaltale.domain.model.place.Spot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CraterTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Soil_Dirt",
                "Soil_Grass_Cold_Full",
                "Soil_Gravel",
                "Soil_Basalt_Gravel",
                "Soil_Sand_Red",
                "Soil_Snow",
                "Rock_Stone",
                "Rock_Sandstone_White",
                "Plant_Grass_Lush",
                "Plant_Leaves_Oak"
            })
    void natureBreaks(String id) {
        assertThat(Crater.natural(id)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Empty",
                "Rock_Stone_Brick",
                "Rock_Stone_Cobble",
                "Rock_Bedrock",
                "Rock_Gem_Ruby",
                "Rock_Crystal_Blue_Block",
                "Soil_Clay_Blue",
                "Soil_Dirt_Tilled",
                "Soil_Pathway",
                "Plant_Crop_Wheat_Block",
                "Plant_Sapling_Oak",
                "Wood_Oak_Planks",
                "Ore_Iron_Stone"
            })
    void whatPeopleMakeOrKeepDoesNot(String id) {
        assertThat(Crater.natural(id)).isFalse();
    }

    @Test
    void atMostThirtyBlocksUnderTheSpot() {
        Spot above = new Spot("default", -3.5, 65, 8.9);

        assertThat(Crater.blocks(above))
                .hasSizeLessThanOrEqualTo(30)
                .doesNotHaveDuplicates()
                .allMatch(block -> block.y() < 65);
        assertThat(Crater.blocks(above).getFirst().y()).isEqualTo(64);
        assertThat(Crater.blocks(above)).anyMatch(block -> block.x() == -4 && block.z() == 8);
    }
}
