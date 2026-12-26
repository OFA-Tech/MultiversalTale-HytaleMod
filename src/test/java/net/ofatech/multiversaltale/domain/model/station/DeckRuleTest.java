package net.ofatech.multiversaltale.domain.model.station;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck.Outcome;
import org.junit.jupiter.api.Test;

class DeckRuleTest {

    private static final Spot MIDDLE = new Spot("space", 100, 64, 200);
    private static final String CORNER = "103 64 203";

    private final Map<String, String> built = new HashMap<>();
    private final Set<String> unloaded = new HashSet<>();
    private String breaksAt = "";

    private final DeckRule.Blocks blocks = new DeckRule.Blocks() {
        @Override
        public Optional<String> at(int x, int y, int z) {
            String spot = x + " " + y + " " + z;
            return unloaded.contains(spot) ? Optional.empty() : Optional.of(built.getOrDefault(spot, DeckRule.EMPTY));
        }

        @Override
        public void set(int x, int y, int z, String block) {
            String spot = x + " " + y + " " + z;
            if (spot.equals(breaksAt)) {
                throw new IllegalStateException("no write here");
            }
            if (block.equals(DeckRule.EMPTY)) {
                built.remove(spot);
            } else {
                built.put(spot, block);
            }
        }
    };

    @Test
    void anEmptySpotGetsAll49Blocks() {
        assertThat(DeckRule.place(blocks, MIDDLE)).isEqualTo(Outcome.PLACED);
        assertThat(built).hasSize(49).containsEntry("97 64 197", DeckRule.FLOOR).containsKey(CORNER);
    }

    @Test
    void aChestAtOnePositionKeepsEveryBlockAsItIs() {
        built.put(CORNER, "Furniture_Chest");

        assertThat(DeckRule.place(blocks, MIDDLE)).isEqualTo(Outcome.TAKEN);
        assertThat(built).containsExactly(Map.entry(CORNER, "Furniture_Chest"));
    }

    @Test
    void aPlayersOwnStoneCountsAsTakenToo() {
        built.put(CORNER, DeckRule.FLOOR);

        assertThat(DeckRule.place(blocks, MIDDLE)).isEqualTo(Outcome.TAKEN);
        assertThat(built).hasSize(1);
    }

    @Test
    void landThatCannotBeReadIsNeverTakenForEmpty() {
        unloaded.add(CORNER);

        assertThat(DeckRule.place(blocks, MIDDLE)).isEqualTo(Outcome.UNKNOWN);
        assertThat(built).isEmpty();
    }

    @Test
    void aWriteThatFailsHalfWayLeavesNothingBehind() {
        breaksAt = CORNER;

        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> DeckRule.place(blocks, MIDDLE)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(built).isEmpty();
    }

    @Test
    void takingTheFloorAwayLeavesWhatSomebodyPutThereSince() {
        DeckRule.place(blocks, MIDDLE);
        built.put(CORNER, "Furniture_Chest");

        assertThat(DeckRule.remove(blocks, MIDDLE)).isTrue();
        assertThat(built).containsExactly(Map.entry(CORNER, "Furniture_Chest"));
    }

    @Test
    void floorThatCannotBeReadStaysAndIsSaid() {
        DeckRule.place(blocks, MIDDLE);
        unloaded.add(CORNER);

        assertThat(DeckRule.remove(blocks, MIDDLE)).isFalse();
        assertThat(built).containsExactly(Map.entry(CORNER, DeckRule.FLOOR));
    }
}
