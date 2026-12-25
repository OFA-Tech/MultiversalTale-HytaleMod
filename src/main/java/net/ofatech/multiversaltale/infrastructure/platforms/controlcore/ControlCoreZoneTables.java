package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.model.danger.Zone;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.ZoneTables;

/** Keeps the zones in a table of ControlCore, so admins see two mods with the same id on the Health tab. */
record ControlCoreZoneTables(EntryTable<Zone> zones) implements ZoneTables {

    static ZoneTables connect() {
        return of(ControlCoreApi.get().clashes());
    }

    static ZoneTables of(ClashesApi clashes) {
        return new ControlCoreZoneTables(new ControlCoreSkyTables.Table<>(
                clashes.table("multiversaltale:zones", Text.key("multiversaltale.zones.table", "Zones")), Zone::id));
    }
}
