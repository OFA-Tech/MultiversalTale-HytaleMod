package net.ofatech.multiversaltale.domain.model.danger;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class SuitKindsTest {

    private static final String RADIATION = "multiversaltale:radiation";
    private static final String AIR = "multiversaltale:air";

    private final RecordingLog log = new RecordingLog();
    private final SuitKinds kinds = new SuitKinds(log);

    @Test
    void noOtherModAddsASuitUnderOurId() {
        kinds.register("multiversaltale", 0, suit("Other_Suit", Map.of(), 1));

        assertThat(kinds.of("Other_Suit")).isEmpty();
    }

    @Test
    void everySuitIsInTheSharedTableWhereAdminsSeeTwoModsWithOneItem() {
        Map<String, SuitKind> puts = new LinkedHashMap<>();
        Map<String, SuitKind> chosen = new HashMap<>();
        EntryTable<SuitKind> table = new EntryTable<>() {
            @Override
            public Subscription put(String modId, int priority, SuitKind entry) {
                puts.put(modId + " " + entry.item(), entry);
                chosen.put(entry.item(), entry);
                return () -> puts.remove(modId + " " + entry.item());
            }

            @Override
            public Collection<SuitKind> all() {
                return chosen.values();
            }
        };
        kinds.register("early", 0, suit("Other_Suit", Map.of(), 1));

        kinds.start(table);
        var late = kinds.register("late", 0, suit("Other_Suit", Map.of(), 2));

        assertThat(puts).containsOnlyKeys("multiversaltale MT_Space_Suit", "early Other_Suit", "late Other_Suit");
        // The table's winner counts, which an admin may have chosen.
        assertThat(kinds.of("Other_Suit").orElseThrow().gas()).isEqualTo(2);

        late.close();
        kinds.stop();

        assertThat(puts).isEmpty();
        assertThat(kinds.of("MT_Space_Suit")).isPresent();
    }

    @Test
    void theBasicSuitIsTheFirstEntry() {
        SuitKind basic = kinds.of("MT_Space_Suit").orElseThrow();

        assertThat(basic.slot()).isEqualTo(SuitKind.Slot.CHEST);
        assertThat(basic.gas()).isEqualTo(Suit.BASIC_GAS);
        assertThat(basic.covers()).containsEntry(AIR, 1.0).containsEntry(RADIATION, 0.5);
    }

    @Test
    void aClosedSuitProtectsNothing() {
        var handle = kinds.register("other", 0, suit("Other_Suit", Map.of(RADIATION, 1.0), 100));
        assertThat(kinds.of("Other_Suit")).isPresent();

        handle.close();

        assertThat(kinds.of("Other_Suit")).isEmpty();
    }

    @Test
    void theHigherPriorityWinsAndThenTheFirstModId() {
        kinds.register("b", 0, suit("Other_Suit", Map.of(), 1));
        var first = kinds.register("a", 0, suit("Other_Suit", Map.of(), 2));
        assertThat(kinds.of("Other_Suit").orElseThrow().gas()).isEqualTo(2);

        kinds.register("c", 1, suit("Other_Suit", Map.of(), 3));
        first.close();

        assertThat(kinds.of("Other_Suit").orElseThrow().gas()).isEqualTo(3);
    }

    @Test
    void valuesOutOfRangeAreRefusedWithOneLine() {
        refused("other", null);
        refused(" ", suit("Other_Suit", Map.of(), 1));
        refused("other", suit(" ", Map.of(), 1));
        refused("other", suit("MT_Space_Suit", Map.of(), 1));
        refused("other", new SuitKind("Other_Suit", null, Map.of(), 1, true));
        refused("other", suit("Other_Suit", Map.of(RADIATION, 1.1), 1));
        refused("other", suit("Other_Suit", Map.of(RADIATION, -0.1), 1));
        refused("other", suit("Other_Suit", Map.of(RADIATION, Double.NaN), 1));
        refused("other", suit("Other_Suit", Map.of(AIR, 0.5), 1));
        refused("other", suit("Other_Suit", Map.of(), -1));
        refused("other", suit("Other_Suit", Map.of(), 86_401));
        refused("other", suit("Other_Suit", Map.of(), Double.NaN));

        assertThat(kinds.of("Other_Suit")).isEmpty();
        assertThat(kinds.of("MT_Space_Suit").orElseThrow().gas()).isEqualTo(Suit.BASIC_GAS);
    }

    private void refused(String modId, SuitKind kind) {
        int before = log.lines.size();
        kinds.register(modId, 9, kind).close();
        assertThat(log.lines).hasSize(before + 1);
    }

    private static SuitKind suit(String item, Map<String, Double> covers, double gas) {
        return new SuitKind(item, SuitKind.Slot.CHEST, covers, gas, true);
    }
}
