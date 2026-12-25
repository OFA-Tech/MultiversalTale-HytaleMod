package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.model.danger.SuitKind;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.SuitTables;

/** Keeps the suits in a table of ControlCore, so admins see two mods with the same item on the Health tab. */
record ControlCoreSuitTables(EntryTable<SuitKind> suits) implements SuitTables {

    static SuitTables connect() {
        return of(ControlCoreApi.get().clashes());
    }

    static SuitTables of(ClashesApi clashes) {
        return new ControlCoreSuitTables(new ControlCoreSkyTables.Table<>(
                clashes.table("multiversaltale:suits", Text.key("multiversaltale.suits.table", "Suits")),
                SuitKind::item));
    }
}
