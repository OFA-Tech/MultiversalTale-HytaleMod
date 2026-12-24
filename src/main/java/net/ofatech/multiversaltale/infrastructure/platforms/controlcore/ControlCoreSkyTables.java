package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Collection;
import java.util.function.Function;
import net.ofatech.controlcore.api.AddonTable;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;

/** Keeps the entries in ControlCore's tables, so admins see two mods with the same id on the Health tab. */
record ControlCoreSkyTables(EntryTable<SkyEvent> events, EntryTable<SeasonSet> seasons) implements SkyTables {

    static SkyTables connect() {
        return of(ControlCoreApi.get().clashes());
    }

    static SkyTables of(ClashesApi clashes) {
        return new ControlCoreSkyTables(
                new Table<>(
                        clashes.table(
                                "multiversaltale:sky_events", Text.key("multiversaltale.sky.events", "Sky events")),
                        SkyEvent::id),
                new Table<>(
                        clashes.table("multiversaltale:seasons", Text.key("multiversaltale.sky.seasons", "Seasons")),
                        SeasonSet::id));
    }

    private record Table<T>(AddonTable<T> shared, Function<T, String> id) implements EntryTable<T> {

        @Override
        public Subscription put(String modId, int priority, T entry) {
            return shared.put(modId, id.apply(entry), priority, entry)::close;
        }

        @Override
        public Collection<T> all() {
            return shared.all().values();
        }
    }
}
