package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import net.ofatech.controlcore.application.clashes.ClashesService;
import net.ofatech.controlcore.application.runtime.ClashesApiService;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import org.junit.jupiter.api.Test;

/** Against ControlCore's own table. Its services are not used by a table, so it gets none. */
class ControlCoreDangerTablesTest {

    @Test
    void ofTwoModsWithOneIdThereIsOneWinnerWhateverTheOrder() {
        EntryTable<Danger> table = ControlCoreDangerTables.of(
                        new ClashesApiService(new ClashesService(null, null, null, null), null))
                .dangers();
        Danger first = toxin();
        Danger second = toxin();

        Subscription low = table.put("aaa", 0, first);
        Subscription high = table.put("zzz", 1, second);
        assertThat(table.all()).singleElement().isSameAs(second);
        high.close();
        table.put("zzz", 0, second);
        assertThat(table.all()).singleElement().isSameAs(first);
        low.close();
        assertThat(table.all()).singleElement().isSameAs(second);
    }

    private static Danger toxin() {
        return new Danger(
                "shared:toxin",
                "Toxin",
                10,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                false,
                true,
                new Danger.Texts("a", Optional.empty(), "b", Optional.empty()));
    }
}
