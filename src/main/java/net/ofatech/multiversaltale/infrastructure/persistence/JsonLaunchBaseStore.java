package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.ports.place.LaunchBaseStore;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * {@code launch-bases.json}. A file that cannot be read is left as it is: without it nobody knows which blocks are a
 * base's, so nothing is placed or removed.
 */
public final class JsonLaunchBaseStore implements LaunchBaseStore {

    private static final int VERSION = 1;

    private final Path file;
    private final Log log;
    private final Map<String, LaunchBase> bases = new LinkedHashMap<>();
    /** Records we cannot read, written back as they were. */
    private final Map<String, JsonElement> damaged = new LinkedHashMap<>();

    private final boolean readable;

    public JsonLaunchBaseStore(Path folder, Log log) {
        file = folder.resolve("launch-bases.json");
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
            saved.getAsJsonObject("bases").entrySet().forEach(entry -> {
                try {
                    bases.put(
                            entry.getKey(),
                            read(entry.getKey(), entry.getValue().getAsJsonObject()));
                } catch (RuntimeException e) {
                    damaged.put(entry.getKey(), entry.getValue());
                    log.error(
                            "The launch base " + entry.getKey() + " in " + file
                                    + " cannot be read; it is kept there and not used",
                            e);
                }
            });
            return true;
        } catch (IOException | RuntimeException e) {
            bases.clear();
            log.error("The launch bases in " + file + " cannot be read, so none can be placed or removed", e);
            return false;
        }
    }

    private static LaunchBase read(String id, JsonObject base) {
        return new LaunchBase(
                id,
                base.get("world").getAsString(),
                new Cell(
                        base.get("x").getAsInt(),
                        base.get("y").getAsInt(),
                        base.get("z").getAsInt()),
                base.get("facing").getAsInt(),
                base.get("air").getAsBoolean(),
                LaunchBase.State.valueOf(base.get("state").getAsString()),
                Optional.ofNullable(base.get("claim")).map(claim -> claim.getAsString()));
    }

    @Override
    public boolean readable() {
        return readable;
    }

    @Override
    public synchronized List<LaunchBase> all() {
        return List.copyOf(bases.values());
    }

    @Override
    public synchronized boolean keep(LaunchBase base) {
        if (!readable) {
            return false;
        }
        LaunchBase before = bases.put(base.id(), base);
        if (save()) {
            return true;
        }
        if (before == null) {
            bases.remove(base.id());
        } else {
            bases.put(base.id(), before);
        }
        return false;
    }

    @Override
    public synchronized boolean forget(String id) {
        if (!readable) {
            return false;
        }
        LaunchBase before = bases.remove(id);
        if (before == null || save()) {
            return true;
        }
        bases.put(id, before);
        return false;
    }

    private boolean save() {
        JsonObject records = new JsonObject();
        bases.forEach((id, base) -> {
            JsonObject record = new JsonObject();
            record.addProperty("world", base.world());
            record.addProperty("x", base.centre().x());
            record.addProperty("y", base.centre().y());
            record.addProperty("z", base.centre().z());
            record.addProperty("facing", base.facing());
            record.addProperty("air", base.air());
            record.addProperty("state", base.state().name());
            base.claim().ifPresent(claim -> record.addProperty("claim", claim));
            records.add(id, record);
        });
        damaged.forEach(records::add);
        JsonObject saved = new JsonObject();
        saved.addProperty("version", VERSION);
        saved.add("bases", records);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path next = file.resolveSibling("launch-bases.json.tmp");
            Files.writeString(
                    next,
                    new GsonBuilder()
                            .serializeNulls()
                            .setPrettyPrinting()
                            .create()
                            .toJson(saved));
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            log.error("Could not save the launch bases to " + file, e);
            return false;
        }
    }
}
