package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The mod's own place sheets, changed by an admin's file of the same name. A wrong file never stops the others. */
public final class PlaceFiles implements PlaceSource {

    private static final List<String> SHIPPED = List.of("moon.json", "open_space.json");

    private final Map<String, String> shipped;
    private final Path folder;
    private final Log log;

    /** @param shipped text of each sheet by file name */
    public PlaceFiles(Map<String, String> shipped, Path folder, Log log) {
        this.shipped = shipped;
        this.folder = folder;
        this.log = log;
    }

    public static Map<String, String> shipped() {
        Map<String, String> sheets = new TreeMap<>();
        for (String name : SHIPPED) {
            try (InputStream sheet = PlaceFiles.class.getResourceAsStream("/sheets/" + name)) {
                sheets.put(name, new String(sheet.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return sheets;
    }

    @Override
    public PlaceCatalog load() {
        List<PlaceSheet> places = new ArrayList<>();
        List<PlaceCatalog.Problem> problems = new ArrayList<>();
        shipped.forEach((name, text) -> {
            JsonObject original;
            PlaceSheet sheet;
            try {
                original = parse(text);
                sheet = new PlaceSheetReader(original, Set.of()).read();
            } catch (IllegalArgumentException e) {
                report(problems, name, "this place is off: " + e.getMessage());
                return;
            }
            Path changes = folder.resolve(name);
            if (Files.exists(changes)) {
                try {
                    sheet = change(original, parse(Files.readString(changes)));
                } catch (IOException e) {
                    report(problems, name, "the server's own file is ignored: it cannot be opened (" + e + ")");
                } catch (IllegalArgumentException e) {
                    report(problems, name, "the server's own file is ignored: " + e.getMessage());
                }
            }
            places.add(sheet);
        });
        reportUnknownFiles(problems);
        return new PlaceCatalog(List.copyOf(places), List.copyOf(problems));
    }

    private static JsonObject parse(String text) {
        try {
            return PlaceSheetReader.object(JsonParser.parseString(text), "the file");
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("the file is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static PlaceSheet change(JsonObject original, JsonObject changes) {
        JsonObject merged = original.deepCopy();
        JsonObject sources =
                original.has("sources") ? original.getAsJsonObject("sources").deepCopy() : new JsonObject();
        Set<String> originalSources = Set.copyOf(sources.keySet());
        Set<String> setByAdmin = new HashSet<>();
        for (Map.Entry<String, JsonElement> change : changes.entrySet()) {
            String field = change.getKey();
            JsonElement value = change.getValue();
            if (field.equals("sources")) {
                PlaceSheetReader.object(value, "sources").entrySet().forEach(source -> {
                    JsonElement before = sources.get(source.getKey());
                    PlaceSheetReader.check(
                            before == null || before.equals(source.getValue()),
                            "sources." + source.getKey() + " belongs to the original; use another name");
                    sources.add(source.getKey(), source.getValue());
                });
                continue;
            }
            PlaceSheetReader.check(
                    !field.equals("id") || value.equals(original.get("id")), "id cannot be changed; leave it out");
            merged.add(field, withoutBorrowedSource(original.get(field), value, originalSources));
            setByAdmin.add(field);
        }
        merged.add("sources", sources);
        return new PlaceSheetReader(merged, setByAdmin).read();
    }

    /** A changed number no longer has the original's source or rule, even if the admin copied that line too. */
    private static JsonElement withoutBorrowedSource(JsonElement before, JsonElement now, Set<String> originalSources) {
        if (!now.isJsonObject() || sameNumbers(before, now.getAsJsonObject())) {
            return now;
        }
        JsonObject changed = now.getAsJsonObject().deepCopy();
        JsonElement source = changed.get("source");
        if (source != null && source.isJsonPrimitive() && originalSources.contains(source.getAsString())) {
            changed.remove("source");
        }
        if (before != null
                && before.isJsonObject()
                && changed.has("rule")
                && changed.get("rule").equals(before.getAsJsonObject().get("rule"))) {
            changed.remove("rule");
        }
        return changed;
    }

    private static boolean sameNumbers(JsonElement before, JsonObject now) {
        if (before == null || !before.isJsonObject()) {
            return false;
        }
        return Stream.of("value", "unit", "shares")
                .allMatch(key -> Objects.equals(before.getAsJsonObject().get(key), now.get(key)));
    }

    private void reportUnknownFiles(List<PlaceCatalog.Problem> problems) {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> files = Files.list(folder)) {
            files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".json") && !shipped.containsKey(name))
                    .sorted()
                    .forEach(name -> report(problems, name, "there is no place with this file name"));
        } catch (IOException e) {
            log.error("Could not list the place files in " + folder, e);
        }
    }

    private void report(List<PlaceCatalog.Problem> problems, String file, String reason) {
        problems.add(new PlaceCatalog.Problem(file, reason));
        log.warn("Place file " + file + ": " + reason);
    }
}
