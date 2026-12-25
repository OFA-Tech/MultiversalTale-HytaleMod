package net.ofatech.multiversaltale.fakes;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;

public final class FakeSkyTables implements SkyTables {

    private final Table<SkyEvent> events = new Table<>(SkyEvent::id);
    private final Table<SeasonSet> seasons = new Table<>(SeasonSet::id);

    public boolean broken;
    public boolean seasonsFailOnce;

    @Override
    public EntryTable<SkyEvent> events() {
        if (broken) {
            throw new IllegalStateException("the table is broken");
        }
        return events;
    }

    @Override
    public EntryTable<SeasonSet> seasons() {
        if (seasonsFailOnce) {
            seasonsFailOnce = false;
            throw new IllegalStateException("the season table is broken");
        }
        return seasons;
    }

    private static final class Table<T> implements EntryTable<T> {

        private final Map<String, T> all = new LinkedHashMap<>();
        private final Function<T, String> id;

        private Table(Function<T, String> id) {
            this.id = id;
        }

        @Override
        public Subscription put(String modId, int priority, T entry) {
            all.put(id.apply(entry), entry);
            return () -> all.remove(id.apply(entry));
        }

        @Override
        public Collection<T> all() {
            return List.copyOf(all.values());
        }
    }
}
