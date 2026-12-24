package net.ofatech.multiversaltale.application.sky;

import java.util.List;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.place.SkyFiles;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The sky events and season sets of this server. */
public final class SkyEntries {

    private final SkyFiles files;
    private final SkyList<SkyEvent> events;
    private final SkyList<SeasonSet> seasons;

    public SkyEntries(SkyFiles files, Log log) {
        this.files = files;
        events = new SkyList<>(SkyEvent::id, log);
        seasons = new SkyList<>(SeasonSet::id, log);
    }

    SkyList<SkyEvent> events() {
        return events;
    }

    SkyList<SeasonSet> seasons() {
        return seasons;
    }

    void start(SkyTables tables) {
        reload();
        events.start(tables.events());
        seasons.start(tables.seasons());
        events.judge();
        seasons.judge();
    }

    void stop() {
        events.stop();
        seasons.stop();
    }

    /** Reads the admins' files again and says what is wrong with them. */
    public List<PlaceCatalog.Problem> reload() {
        events.change(files.events());
        seasons.change(files.seasons());
        return Stream.of(files.problems(), events.judge(), seasons.judge())
                .flatMap(List::stream)
                .toList();
    }
}
