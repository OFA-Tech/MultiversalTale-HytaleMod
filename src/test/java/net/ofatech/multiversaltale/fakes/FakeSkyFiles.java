package net.ofatech.multiversaltale.fakes;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.place.SkyFiles;

public final class FakeSkyFiles implements SkyFiles {

    public List<EntryChange<SkyEvent>> events = List.of();
    public List<EntryChange<SeasonSet>> seasons = List.of();
    public int reads;
    public List<PlaceCatalog.Problem> problems = List.of();

    @Override
    public List<PlaceCatalog.Problem> problems() {
        return problems;
    }

    @Override
    public List<EntryChange<SkyEvent>> events() {
        reads++;
        return events;
    }

    @Override
    public List<EntryChange<SeasonSet>> seasons() {
        return seasons;
    }

    @Override
    public net.ofatech.multiversaltale.domain.model.sky.SkyEvent event(String json) {
        throw new IllegalArgumentException("not a real reader");
    }
}
