package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import net.ofatech.multiversaltale.domain.ports.place.OreBudget;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The count in {@code ore.json}. Days are those of UTC. */
public final class JsonOreBudget implements OreBudget {

    private static final Duration APART = Duration.ofHours(1);
    private static final int A_DAY = 12;
    private static final int VERSION = 1;

    private final Path file;
    private final Log log;

    public JsonOreBudget(Path folder, Log log) {
        file = folder.resolve("ore.json");
        this.log = log;
    }

    @Override
    public synchronized boolean take(Instant now) {
        try {
            int today = 0;
            if (Files.exists(file)) {
                JsonObject saved =
                        JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (saved.has("version") && saved.get("version").getAsInt() > VERSION) {
                    throw new IllegalStateException("made by a newer version of the mod");
                }
                Instant last = Instant.parse(saved.get("last").getAsString());
                // Also true for a clock that was set back.
                if (now.isBefore(last.plus(APART))) {
                    return false;
                }
                // Read on any day: a damaged file is never counted over.
                int counted = saved.get("today").getAsInt();
                if (counted < 0) {
                    throw new IllegalStateException("a negative count");
                }
                if (day(last).equals(day(now))) {
                    today = counted;
                }
            }
            if (today >= A_DAY) {
                return false;
            }
            JsonObject saved = new JsonObject();
            saved.addProperty("version", VERSION);
            saved.addProperty("last", now.toString());
            saved.addProperty("today", today + 1);
            Path next = file.resolveSibling("ore.json.tmp");
            Files.writeString(next, saved.toString());
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException | RuntimeException e) {
            log.error("The ore count in " + file + " cannot be used, so crashes leave no ore", e);
            return false;
        }
    }

    private static LocalDate day(Instant instant) {
        return LocalDate.ofInstant(instant, ZoneOffset.UTC);
    }
}
