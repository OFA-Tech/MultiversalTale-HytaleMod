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
    private final WeatherKinds kinds;
    private boolean started;

    public SkyEntries(SkyFiles files, Log log, Clock clock) {
        this.files = files;
        kinds = new WeatherKinds(log, System::nanoTime);
        events = new SkyList<>(SkyEvent::id, log, clock);
        seasons = new SkyList<>(SeasonSet::id, log, clock);
    }

    SkyList<SkyEvent> events() {
        return events;
    }

    SkyEvent event(String json) {
        return files.event(json);
    }

    SkyList<SeasonSet> seasons() {
        return seasons;
    }

    WeatherKinds kinds() {
        return kinds;
    }

    /** Whichever module of the sky starts first hands the tables over; the other one's call does nothing. */
    void start(SkyTables tables) {
        if (started) {
            return;
        }
        read();
        try {
            events.start(tables.events());
            seasons.start(tables.seasons());
        } catch (Throwable e) {
            // The other module tries again, from nothing.
            events.leave();
            seasons.leave();
            throw e;
        }
        started = true;
    }

    private boolean modsAdded;

    /** Whether all mods have had their chance to add their entries. */
    boolean serverStarted() {
        return modsAdded;
    }

    void allModsStarted() {
        modsAdded = true;
        events.serverStarted();
        seasons.serverStarted();
    }

    void stop() {
        started = false;
        events.stop();
        seasons.stop();
        kinds.stop();
    }

    private void read() {
        events.change(files.events());
        seasons.change(files.seasons());
    }

    /** Reads the admins' files again and says what is wrong with them. */
    public List<PlaceCatalog.Problem> reload() {
        read();
        // An admin asks, so the server runs, also if this mod was loaded after its start.
        allModsStarted();
        return Stream.of(files.problems(), events.judge(), seasons.judge())
                .flatMap(List::stream)
                .toList();
    }
}
