package net.ofatech.multiversaltale.application.place;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * The micro-planet shrink rule: a micro-planet whose station air is known and under half the admin threshold for 72
 * real hours becomes an ordinary station at its current logical spot, after a warning. The check runs rarely (every
 * 10 real minutes), only for open micro-planets, on the open-space world's thread, and caps what one check adds to
 * the check interval so server-off time never counts.
 */
public final class StationShrink {

    private static final String OPEN_SPACE = "multiversaltale:open_space";
    private static final Duration INTERVAL = Duration.ofMinutes(10);
    /** 72 hours of known, under-half air, in seconds. */
    public static final long LIMIT_SECONDS = 72L * 3600;
    /** One check interval, in seconds. */
    public static final long INTERVAL_SECONDS = INTERVAL.getSeconds();

    private final Stations stations;
    private final Rooms rooms;
    private final Places places;
    private final PlaceSettings settings;
    private final Clock clock;
    private final Players players;
    private final Messenger messenger;
    private final Translations translations;
    private final Log log;
    /** Null until the first check, so the server does not fabricate time before it has ever checked. */
    private Instant lastCheck;

    public StationShrink(
            Stations stations,
            Rooms rooms,
            Places places,
            PlaceSettings settings,
            Clock clock,
            Players players,
            Messenger messenger,
            Translations translations,
            Log log) {
        this.stations = stations;
        this.rooms = rooms;
        this.places = places;
        this.settings = settings;
        this.clock = clock;
        this.players = players;
        this.messenger = messenger;
        this.translations = translations;
        this.log = log;
    }

    /** One rare check on the open-space world's thread. Called from that world's every-tick. */
    public void tick(String world) {
        String openWorld = places.get(OPEN_SPACE).map(PlaceSheet::worldName).orElse(null);
        if (openWorld == null || !openWorld.equals(world)) {
            return;
        }
        if (clock == null || settings == null) {
            return;
        }
        int threshold = settings.microPlanetAir();
        Instant now = clock.now();
        if (lastCheck == null) {
            lastCheck = now;
            return;
        }
        // Return early while less than one interval has passed, without moving lastCheck, so server-off time never
        // counts and the air is walked at most once per interval.
        long elapsed = Duration.between(lastCheck, now).getSeconds();
        if (elapsed < INTERVAL.getSeconds()) {
            return;
        }
        long added = Math.min(elapsed, INTERVAL.getSeconds());
        lastCheck = now;
        List<Station> started = new ArrayList<>();
        List<Station> shrunk = new ArrayList<>();
        for (Station station : List.copyOf(stations.all())) {
            if (station.state() != Station.State.OPEN || !station.microPlanet()) {
                continue;
            }
            // Read by id and apply atomically under the station lock, so a rename/member/close/undo on another thread
            // cannot be overwritten by this save.
            StationShrink.Applied applied = stations.applyShrink(station.id(), world, added, threshold, LIMIT_SECONDS);
            if (applied == null) {
                continue;
            }
            if (applied.shrunk) {
                shrunk.add(applied.station);
            } else if (applied.warnStart) {
                started.add(applied.station);
            }
        }
        started.forEach(s -> toAll(
                s, p -> messenger.send(p, text(p, "shrink.start", s.name(), String.valueOf(threshold), hoursLeft(s)))));
        shrunk.forEach(s -> toAll(s, p -> messenger.send(p, text(p, "shrink.done", s.name(), null, null))));
    }

    /** Told to a joining player whose station is mid-shrink; repeated on each join while it runs. */
    public void warnJoin(PlayerId player) {
        if (clock == null || settings == null) {
            return;
        }
        int threshold = settings.microPlanetAir();
        for (Station station : stations.all()) {
            if (station.state() != Station.State.OPEN || !station.microPlanet()) {
                continue;
            }
            long seconds = station.shrinkSeconds();
            if (seconds <= 0 || seconds >= LIMIT_SECONDS) {
                continue;
            }
            if (!station.has(player)) {
                continue;
            }
            messenger.send(
                    player, text(player, "shrink.join", station.name(), String.valueOf(threshold), hoursLeft(station)));
        }
    }

    private String hoursLeft(Station station) {
        long left = LIMIT_SECONDS - station.shrinkSeconds();
        return (left + 3599) / 3600 + " h";
    }

    private String text(PlayerId player, String key, String station, String limit, String time) {
        String t = translations.text(player, "multiversaltale.station." + key);
        t = t.replace("{station}", station);
        if (limit != null) {
            t = t.replace("{limit}", limit);
        }
        if (time != null) {
            t = t.replace("{time}", time);
        }
        return t;
    }

    private void toAll(Station station, Consumer<PlayerId> text) {
        players.online().stream()
                .map(PlayerInfo::id)
                .filter(player -> station.has(player))
                .forEach(text);
    }

    /** Result of applying one shrink tick to a station. */
    static final class Applied {
        final boolean warnStart;
        final boolean shrunk;
        final Station station;

        Applied(boolean warnStart, boolean shrunk, Station station) {
            this.warnStart = warnStart;
            this.shrunk = shrunk;
            this.station = station;
        }
    }
}
