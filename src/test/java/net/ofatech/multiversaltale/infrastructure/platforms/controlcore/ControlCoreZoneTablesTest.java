package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.Set;
import net.ofatech.controlcore.application.clashes.ClashesService;
import net.ofatech.controlcore.application.runtime.ClashesApiService;
import net.ofatech.multiversaltale.domain.model.danger.Zone;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import org.junit.jupiter.api.Test;

class ControlCoreZoneTablesTest {

    private final EntryTable<Zone> table = ControlCoreZoneTables.of(
                    new ClashesApiService(new ClashesService(null, null, null, null), null))
            .zones();

    @Test
    void ofTwoModsWithOneIdTheHigherPriorityWinsThenTheFirstInTheAlphabet() {
        var beta = table.put("beta", 0, zone("multiversaltale:cold"));
        table.put("alpha", 0, zone("multiversaltale:heat"));
        assertThat(table.all()).extracting(Zone::danger).containsExactly("multiversaltale:heat");

        var high = table.put("zulu", 1, zone("multiversaltale:radiation"));
        assertThat(table.all()).extracting(Zone::danger).containsExactly("multiversaltale:radiation");

        high.close();
        beta.close();
        assertThat(table.all()).extracting(Zone::danger).containsExactly("multiversaltale:heat");
    }

    private static Zone zone(String danger) {
        return new Zone(
                "test:swamp",
                "test:space",
                Optional.empty(),
                Set.of("Swamp"),
                danger,
                1,
                Optional.empty(),
                Optional.empty());
    }
}
