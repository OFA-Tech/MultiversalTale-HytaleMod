package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.PlayerData;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** {@link PlayerData} kept in memory and written to one JSON file on {@link #flush()}. */
public final class JsonPlayerDataStore implements PlayerData {

    private static final int VERSION = 1;

    private final JsonFile file;
    private final Map<UUID, Map<String, String>> data = new ConcurrentHashMap<>();
    private final Path path;
    private final Log log;
    private volatile boolean dirty;

    public JsonPlayerDataStore(Path file, Log log) {
        this.file = new JsonFile(file, log, "player data");
        this.path = file;
        this.log = log;
        load();
    }

    @Override
    public Optional<String> get(PlayerId player, String key) {
        return Optional.ofNullable(data.getOrDefault(player.value(), Map.of()).get(key));
    }

    @Override
    public void put(PlayerId player, String key, String value) {
        data.computeIfAbsent(player.value(), id -> new ConcurrentHashMap<>()).put(key, value);
        dirty = true;
    }

    @Override
    public void remove(PlayerId player, String key) {
        Map<String, String> values = data.get(player.value());
        if (values != null && values.remove(key) != null) {
            dirty = true;
        }
    }

    @Override
    public synchronized void flush() {
        if (!dirty) {
            return;
        }
        dirty = false;
        Map<UUID, Map<String, String>> snapshot = new TreeMap<>();
        data.forEach((id, values) -> snapshot.put(id, new TreeMap<>(values)));
        if (!file.write(new Stored(VERSION, snapshot), Stored.class)) {
            dirty = true;
        }
    }

    /** A file without a version is the players' map alone. */
    private void load() {
        file.<JsonElement>read(JsonElement.class).ifPresent(found -> {
            try {
                JsonObject top = found.getAsJsonObject();
                int version = top.has("version") ? top.get("version").getAsInt() : 0;
                if (version > VERSION) {
                    file.leaveAlone("it was made by a newer version of the mod");
                    return;
                }
                int skipped = 0;
                int players = 0;
                for (var entry : (version == 0 ? top : top.getAsJsonObject("players")).entrySet()) {
                    int bad = take(entry.getKey(), entry.getValue());
                    skipped += bad;
                    players += bad > 0 ? 1 : 0;
                }
                if (skipped > 0) {
                    keepOriginal("Skipped " + skipped + " unreadable entries or values of " + players + " players");
                }
                if (version == 0) {
                    file.copy(".v0");
                }
            } catch (RuntimeException e) {
                data.clear();
                file.broken(e);
            }
        });
    }

    /** How many things of this player's entry cannot be read; a whole entry counts as one. */
    private int take(String player, JsonElement saved) {
        UUID id;
        try {
            id = UUID.fromString(player);
        } catch (IllegalArgumentException e) {
            return 1;
        }
        if (!saved.isJsonObject()) {
            return 1;
        }
        Map<String, String> values = new ConcurrentHashMap<>();
        int skipped = 0;
        for (var value : saved.getAsJsonObject().entrySet()) {
            if (value.getValue().isJsonPrimitive()) {
                values.put(value.getKey(), value.getValue().getAsString());
            } else {
                skipped++;
            }
        }
        data.put(id, values);
        return skipped;
    }

    private void keepOriginal(String what) {
        try {
            log.warn(what + "; the file as it was is kept as " + JsonFile.keepCopy(path, ".skipped"));
        } catch (IOException e) {
            file.leaveAlone(what + " and no copy of it could be made (" + e.getMessage() + ")");
        }
    }

    private record Stored(int version, Map<UUID, Map<String, String>> players) {}
}
