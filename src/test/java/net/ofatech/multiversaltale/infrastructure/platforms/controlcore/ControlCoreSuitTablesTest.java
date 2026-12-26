package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import net.ofatech.controlcore.application.clashes.ClashesService;
import net.ofatech.controlcore.application.runtime.ClashesApiService;
import net.ofatech.multiversaltale.domain.model.danger.SuitKind;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import org.junit.jupiter.api.Test;

class ControlCoreSuitTablesTest {

    private final EntryTable<SuitKind> table = ControlCoreSuitTables.of(
                    new ClashesApiService(new ClashesService(null, null, null, null), null))
            .suits();

    @Test
    void twoModsSuitsForOneItemAreToldApartByTheItem() {
        table.put("beta", 0, suit("Suit_A", 10));
        table.put("alpha", 0, suit("Suit_A", 20));
        table.put("alpha", 0, suit("Suit_B", 30));

        assertThat(table.all())
                .extracting(SuitKind::item, SuitKind::gas)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("Suit_A", 20.0),
                        org.assertj.core.groups.Tuple.tuple("Suit_B", 30.0));
    }

    private static SuitKind suit(String item, double gas) {
        return new SuitKind(item, SuitKind.Slot.CHEST, Map.of(), gas, false);
    }
}
