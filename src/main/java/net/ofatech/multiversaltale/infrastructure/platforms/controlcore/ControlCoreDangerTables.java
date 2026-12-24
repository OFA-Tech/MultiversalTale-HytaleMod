package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.ports.place.DangerTables;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;

/** Keeps the dangers in a table of ControlCore, so admins see two mods with the same id on the Health tab. */
record ControlCoreDangerTables(EntryTable<Danger> dangers) implements DangerTables {

    static DangerTables connect() {
        return of(ControlCoreApi.get().clashes());
    }

    static DangerTables of(ClashesApi clashes) {
        return new ControlCoreDangerTables(new ControlCoreSkyTables.Table<>(
                clashes.table("multiversaltale:dangers", Text.key("multiversaltale.dangers.table", "Dangers")),
                Danger::id));
    }
}
