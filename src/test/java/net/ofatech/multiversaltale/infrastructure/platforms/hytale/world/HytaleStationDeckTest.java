package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hypixel.hytale.math.util.ChunkUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.station.DeckRule;
import org.junit.jupiter.api.Test;

class HytaleStationDeckTest {

    @Test
    void everySectionTheFloorReachesIsLoaded() {
        // The middle of a section, across a border, and across zero.
        for (double middle : new double[] {16.5, 32.5, 0.5, -31.5, 1024.5}) {
            Spot spot = new Spot("space", middle, 129, middle);
            Set<List<Integer>> loaded = HytaleStationDeck.sections(spot);

            DeckRule.Blocks blocks = new DeckRule.Blocks() {
                @Override
                public Optional<String> at(int x, int y, int z) {
                    assertThat(loaded)
                            .contains(List.of(
                                    ChunkUtil.chunkCoordinate(x),
                                    ChunkUtil.chunkCoordinate(y),
                                    ChunkUtil.chunkCoordinate(z)));
                    return Optional.of(DeckRule.EMPTY);
                }

                @Override
                public void set(int x, int y, int z, String block) {}
            };
            DeckRule.place(blocks, spot);
        }
        assertThat(HytaleStationDeck.sections(new Spot("space", 32.5, 129, 32.5)))
                .hasSize(4);
    }

    @Test
    void waterAndBlocksNobodyKnowsAreNeverEmpty() {
        List<Integer> looked = new ArrayList<>();

        assertThat(HytaleStationDeck.name(7, 0, id -> null)).isNotEqualTo(DeckRule.EMPTY);
        assertThat(HytaleStationDeck.name(0, 0, id -> {
                    looked.add(id);
                    return null;
                }))
                .isEqualTo(DeckRule.EMPTY);
        assertThat(looked).isEmpty();
        assertThat(HytaleStationDeck.name(0, 5, id -> null)).isNotEqualTo(DeckRule.EMPTY);
        assertThat(HytaleStationDeck.name(0, 5, id -> "Rock_Stone")).isEqualTo(DeckRule.FLOOR);
    }

    @Test
    void aRemovalThatCouldNotSeeEveryBlockFails() {
        HytaleStationDeck.removed(true);
        assertThatThrownBy(() -> HytaleStationDeck.removed(false)).isInstanceOf(IllegalStateException.class);
    }
}
