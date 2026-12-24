package net.ofatech.multiversaltale.application.sky;

import java.util.List;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.place.SkyFiles;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The sky events and season sets of this server. */
public final class SkyEntries {

    private final SkyFiles files;
    private final SkyList<SkyEvent> events;
    private final SkyList<SeasonSet> seasons;

    public SkyEntries(SkyFiles files, Log log, Clock clock) {
        this.files = files;
        events = new SkyList<>(SkyEvent::id, log, clock);
        seasons = new SkyList<>(SeasonSet::id, log, clock);
    }

    SkyList<SkyEvent> events() {
        return events;
    }

    SkyList<SeasonSet> seasons() {
        return seasons;
    }

    void start(SkyTables tables) {
        read();
        events.start(tables.events());
        seasons.start(tables.seasons());
    }

    void serverStarted() {
        events.serverStarted();
        seasons.serverStarted();
    }

    void stop() {
        events.stop();
        seasons.stop();
    }

    private void read() {
        events.change(files.events());
        seasons.change(files.seasons());
    }

    /** Reads the admins' files again and says what is wrong with them. */
    public List<PlaceCatalog.Problem> reload() {
        read();
        // An admin asks, so the server runs, also if this mod was loaded after its start.
        serverStarted();
        return Stream.of(files.problems(), events.judge(), seasons.judge())
                .flatMap(List::stream)
                .toList();
    }
}
