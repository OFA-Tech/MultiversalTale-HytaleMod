package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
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
    private static final Type FILE_TYPE = new TypeToken<Map<UUID, Map<String, String>>>() {}.getType();

    private final JsonFile file;
    private final Map<UUID, Map<String, String>> data = new ConcurrentHashMap<>();
    private volatile boolean dirty;

    public JsonPlayerDataStore(Path file, Log log) {
        this.file = new JsonFile(file, log, "player data");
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
                Map<UUID, Map<String, String>> players =
                        new Gson().fromJson(version == 0 ? top : top.get("players"), FILE_TYPE);
                players.forEach((id, values) -> data.put(id, new ConcurrentHashMap<>(values)));
                if (version == 0) {
                    file.copy(".v0");
                }
            } catch (RuntimeException e) {
                data.clear();
                file.broken(e);
            }
        });
    }

    private record Stored(int version, Map<UUID, Map<String, String>> players) {}
}
