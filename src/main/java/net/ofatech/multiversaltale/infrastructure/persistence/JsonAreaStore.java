package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * {@code open-space-areas.json}: where the areas of added bodies are. Like the stations, a file that cannot be read is
 * left as it is: starting empty would give an added body a place that is already built on.
 */
public final class JsonAreaStore {

    private static final int VERSION = 1;

    private final Path file;
    private final Log log;
    private final Map<String, Area> areas = new LinkedHashMap<>();
    private final boolean readable;

    public record Area(double x, double z, double room) {}

    public JsonAreaStore(Path folder, Log log) {
        file = folder.resolve("open-space-areas.json");
        this.log = log;
        readable = load();
    }

    private boolean load() {
        if (!Files.exists(file)) {
            return true;
        }
        try {
            JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (saved.get("version").getAsInt() > VERSION) {
                throw new IllegalStateException("made by a newer version of the mod");
            }
            saved.getAsJsonObject("areas").entrySet().forEach(entry -> {
                JsonObject area = entry.getValue().getAsJsonObject();
                areas.put(
                        entry.getKey(),
                        new Area(
                                area.get("x").getAsDouble(),
                                area.get("z").getAsDouble(),
                                area.get("room").getAsDouble()));
            });
            return true;
        } catch (IOException | RuntimeException e) {
            areas.clear();
            log.error("The open-space areas in " + file + " cannot be read, so added bodies get no area", e);
            return false;
        }
    }

    public boolean readable() {
        return readable;
    }

    public Map<String, Area> all() {
        return Map.copyOf(areas);
    }

    /** False when it could not be saved; the area must then not be used. */
    public boolean keep(String body, Area area) {
        if (!readable) {
            return false;
        }
        areas.put(body, area);
        JsonObject records = new JsonObject();
        areas.forEach((id, one) -> {
            JsonObject record = new JsonObject();
            record.addProperty("x", one.x());
            record.addProperty("z", one.z());
            record.addProperty("room", one.room());
            records.add(id, record);
        });
        JsonObject saved = new JsonObject();
        saved.addProperty("version", VERSION);
        saved.add("areas", records);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path next = file.resolveSibling("open-space-areas.json.tmp");
            Files.writeString(
                    next, new GsonBuilder().setPrettyPrinting().create().toJson(saved));
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            areas.remove(body);
            log.error("Could not save the open-space areas to " + file, e);
            return false;
        }
    }
}
