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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The mod's own place sheets, changed by an admin's file of the same name. A wrong file never stops the others. */
public final class PlaceFiles implements PlaceSource {

    /** The sums for eclipses take these two orbits for granted. */
    private static final Map<String, String> CIRCLES = Map.of(
            "multiversaltale:earth", "multiversaltale:sun",
            "multiversaltale:moon", "multiversaltale:earth",
            "multiversaltale:mars", "multiversaltale:sun",
            "multiversaltale:phobos", "multiversaltale:mars",
            "multiversaltale:deimos", "multiversaltale:mars");

    private static final List<String> SHIPPED = List.of(
            "mercury.json",
            "venus.json",
            "jupiter.json",
            "saturn.json",
            "uranus.json",
            "neptune.json",
            "pluto.json",
            "io.json",
            "europa.json",
            "ganymede.json",
            "callisto.json",
            "enceladus.json",
            "titan.json",
            "titania.json",
            "triton.json",
            "ceres.json",
            "sun.json",
            "earth.json",
            "moon.json",
            "mars.json",
            "phobos.json",
            "deimos.json",
            "open_space.json",
            "quiet_hollow.json",
            "other_universe.json",
            "other_mars.json");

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
        return load(List.of(), Set.of(), true);
    }

    @Override
    public String idOf(String sheet) {
        JsonObject parsed = parse(sheet);
        PlaceSheetReader reader = new PlaceSheetReader(parsed, Set.of());
        if (reader.place().flatMap(PlaceSheet::realmPlayersMayEnter).isPresent()) {
            parsed.remove("orbit");
        }
        return reader.body().id();
    }

    private static String fileOf(String id) {
        return id.replace(':', '.') + ".json";
    }

    @Override
    public PlaceCatalog load(List<String> fromMods, Set<String> off, boolean allModsStarted) {
        Map<String, String> originals = new LinkedHashMap<>(shipped);
        fromMods.forEach(sheet -> originals.put(fileOf(idOf(sheet)), sheet));
        Map<String, Entry> entries = new LinkedHashMap<>();
        List<PlaceCatalog.Problem> problems = new ArrayList<>();
        originals.forEach((name, text) -> {
            JsonObject original = null;
            Entry entry;
            try {
                original = parse(text);
                entry = readWithoutBrokenOrbit(problems, name, original);
            } catch (IllegalArgumentException e) {
                String reason = "this place is off: " + e.getMessage();
                problems.add(new PlaceCatalog.Problem(name, reason, idIn(original)));
                log.warn("Place file " + name + ": " + reason);
                return;
            }
            Path changes = folder.resolve(name);
            if (Files.exists(changes)) {
                try {
                    entry = change(original, parse(Files.readString(changes)));
                } catch (IOException e) {
                    report(problems, name, "the server's own file is ignored: it cannot be opened (" + e + ")");
                } catch (IllegalArgumentException e) {
                    report(problems, name, "the server's own file is ignored: " + e.getMessage());
                }
            }
            entries.put(name, entry);
            entry.body().extras().keySet().forEach(field -> report(problems, name, field + whatHappensTo(field)));
            entry.place()
                    .ifPresent(place -> place.planetWeather().stream()
                            // Another mod's kind is not there yet when the sheets are read.
                            .filter(weather -> weather.kind().startsWith("multiversaltale:"))
                            .forEach(weather -> PlanetWeather.problem(weather.kind(), place.pressure())
                                    .ifPresent(why -> report(problems, name, why + ", so it does nothing"))));
        });
        if (allModsStarted) {
            Set<String> known = new HashSet<>(originals.keySet());
            off.forEach(id -> known.add(fileOf(id)));
            reportUnknownFiles(problems, known);
        }
        List<SkyBody> sky = checkParents(problems, entries, checkOrbits(problems, entries));
        List<PlaceSheet> places = entries.values().stream()
                .flatMap(entry -> entry.place().stream())
                .toList();
        List<Realm> realms = checkRealms(problems, entries, places);
        return new PlaceCatalog(
                places,
                sky,
                List.copyOf(problems),
                entries.values().stream()
                        .flatMap(entry -> entry.main().stream())
                        .findFirst(),
                realms);
    }

    private List<Realm> checkRealms(
            List<PlaceCatalog.Problem> problems, Map<String, Entry> entries, List<PlaceSheet> places) {
        Set<String> worlds = places.stream().map(PlaceSheet::id).collect(Collectors.toSet());
        worlds.add(SkyEvent.MAIN_WORLD);
        List<Realm> realms = new ArrayList<>();
        entries.forEach((name, entry) -> entry.realm().ifPresent(realm -> {
            if (places.stream()
                    .anyMatch(place -> place.id().equals(realm.id())
                            && place.realmPlayersMayEnter().isPresent())) {
                report(problems, name, "its \"realm\" is ignored: " + realm.id() + " is already a place");
            } else if (worlds.contains(realm.world())) {
                realms.add(realm);
            } else {
                report(problems, name, "its \"realm\" is ignored: in names " + realm.world() + ", which is no world");
            }
        }));
        return List.copyOf(realms);
    }

    private static Optional<String> idIn(JsonObject sheet) {
        return Optional.ofNullable(sheet)
                .map(found -> found.get("id"))
                .filter(id -> id.isJsonPrimitive())
                .map(JsonElement::getAsString);
    }

    private static String whatHappensTo(String extra) {
        return extra.contains(":")
                ? " is not one of our fields. It is kept for the mod that uses it"
                : " is not a field we know. It is kept but does nothing";
    }

    private static Entry read(JsonObject sheet, Set<String> setByAdmin) {
        PlaceSheetReader reader = new PlaceSheetReader(sheet, setByAdmin);
        Optional<PlaceSheet> place = reader.place();
        PlaceSheetReader.check(
                !sheet.has("orbit")
                        || place.flatMap(PlaceSheet::realmPlayersMayEnter).isEmpty(),
                "orbit does not belong in a realm with its own land");
        return new Entry(place, reader.main(), reader.body(), reader.realm());
    }

    private Entry readWithoutBrokenOrbit(List<PlaceCatalog.Problem> problems, String name, JsonObject original) {
        try {
            return read(original, Set.of());
        } catch (IllegalArgumentException e) {
            JsonObject rest = original.deepCopy();
            if (rest.remove("orbit") == null) {
                throw e;
            }
            Entry entry = read(rest, Set.of());
            original.remove("orbit");
            report(problems, name, "its orbit is ignored: " + e.getMessage());
            return entry;
        }
    }

    private List<SkyBody> checkOrbits(List<PlaceCatalog.Problem> problems, Map<String, Entry> entries) {
        Map<String, SkyBody> byId = new HashMap<>();
        Set<String> realms = new HashSet<>();
        entries.values().forEach(entry -> {
            if (entry.isRealm()) {
                realms.add(entry.body().id());
            } else {
                byId.put(entry.body().id(), entry.body());
            }
        });
        List<SkyBody> sky = new ArrayList<>();
        entries.forEach((name, entry) -> {
            if (entry.isRealm()) {
                return;
            }
            Optional<String> wrong = entry.body()
                    .orbit()
                    .map(Orbit::around)
                    .filter(realms::contains)
                    .map(named -> "orbit.around names " + named + ", which is a realm and no body")
                    .or(() -> whatIsWrong(entry.body(), byId));
            wrong.ifPresent(reason -> report(problems, name, "its orbit is ignored: " + reason));
            sky.add(wrong.isPresent() ? entry.body().withoutOrbit() : entry.body());
        });
        return List.copyOf(sky);
    }

    /** Every circle is judged on the sheets as they are, so all of its members are treated alike. */
    private List<SkyBody> checkParents(
            List<PlaceCatalog.Problem> problems, Map<String, Entry> entries, List<SkyBody> sky) {
        Map<String, SkyBody> byId = sky.stream().collect(Collectors.toMap(SkyBody::id, body -> body, (a, b) -> a));
        Map<String, String> files = new HashMap<>();
        entries.forEach((name, entry) -> files.put(entry.body().id(), name));
        return sky.stream()
                .map(body -> {
                    Optional<String> wrong = body.declaredIn()
                            .flatMap(named -> entries.values().stream()
                                            .anyMatch(entry -> entry.isRealm()
                                                    && entry.body().id().equals(named))
                                    ? Optional.of("in names " + named + ", which is a realm and no body")
                                    : whatIsWrongWith(body, named, byId));
                    wrong.ifPresent(
                            reason -> report(problems, files.get(body.id()), "its \"in\" is ignored: " + reason));
                    return wrong.isPresent() ? body.withoutDeclaredIn() : body;
                })
                .toList();
    }

    private static Optional<String> whatIsWrongWith(SkyBody body, String named, Map<String, SkyBody> byId) {
        if (!byId.containsKey(named)) {
            return Optional.of("in names " + named + ", which is not there");
        }
        Set<String> seen = new HashSet<>();
        Optional<String> up = Optional.of(named);
        while (up.isPresent() && seen.add(up.get())) {
            if (up.get().equals(body.id())) {
                return Optional.of("it leads around in a circle, back to " + body.id());
            }
            up = Optional.ofNullable(byId.get(up.get())).flatMap(SkyBody::parent);
        }
        return Optional.empty();
    }

    private static double radius(SkyBody body) {
        return body != null && body.radius() instanceof Fact.Known<Double> radius ? radius.value() : 0;
    }

    private static Optional<String> whatIsWrong(SkyBody body, Map<String, SkyBody> byId) {
        Optional<String> around = body.orbit().map(Orbit::around);
        String onlyAround = CIRCLES.get(body.id());
        if (onlyAround != null && around.isPresent() && !around.get().equals(onlyAround)) {
            return Optional.of("orbit.around must be " + onlyAround);
        }
        if (body.orbit().map(Orbit::distance).orElse(null) instanceof Fact.Known<Double> distance
                && distance.value() * (1 - body.orbit().orElseThrow().oval())
                        <= radius(body) + radius(byId.get(around.orElseThrow()))) {
            return Optional.of("orbit.distance must be more than the two radii together");
        }
        if (around.isPresent() && !byId.containsKey(around.get())) {
            return Optional.of("orbit.around names " + around.get() + ", which is not there");
        }
        Set<String> seen = new HashSet<>();
        while (around.isPresent() && seen.add(around.get())) {
            if (around.get().equals(body.id())) {
                return Optional.of("the orbits lead around in a circle, back to " + body.id());
            }
            around = Optional.ofNullable(byId.get(around.get()))
                    .flatMap(SkyBody::orbit)
                    .map(Orbit::around);
        }
        return Optional.empty();
    }

    static final String MISNAMED = "it is not read: the name must end in .json, in small letters";

    /** Looks like it was meant to be read, but the ending is wrong. */
    static boolean misnamed(String name) {
        String small = name.toLowerCase(Locale.ROOT);
        return (small.endsWith(".json") || small.endsWith(".json.txt")) && !name.endsWith(".json");
    }

    static JsonObject parse(String text) {
        try {
            return PlaceSheetReader.object(JsonParser.parseString(text), "the file");
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("the file is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static Entry change(JsonObject original, JsonObject changes) {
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
            if (field.equals("realm") && value.isJsonNull() && original.has("realm") && original.has("world")) {
                merged.remove("realm");
                continue;
            }
            merged.add(
                    field,
                    PlaceSheetReader.FIELDS.contains(field)
                            ? withoutBorrowedSource(original.get(field), value, originalSources)
                            : value);
            setByAdmin.add(field);
        }
        merged.add("sources", sources);
        return read(merged, setByAdmin);
    }

    /** A changed number no longer has the original's source or rule, even if the admin copied that line too. */
    private static JsonElement withoutBorrowedSource(JsonElement before, JsonElement now, Set<String> originalSources) {
        if (!now.isJsonObject()) {
            return now;
        }
        JsonObject changed = now.getAsJsonObject().deepCopy();
        if (changed.has("around")) {
            JsonObject orbit = before != null && before.isJsonObject() ? before.getAsJsonObject() : new JsonObject();
            changed.entrySet().stream()
                    .filter(part -> PlaceSheetReader.ORBIT_FIELDS.contains(part.getKey()))
                    .forEach(part -> part.setValue(
                            withoutBorrowedSource(orbit.get(part.getKey()), part.getValue(), originalSources)));
            return changed;
        }
        if (sameNumbers(before, changed)) {
            return now;
        }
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

    private void reportUnknownFiles(List<PlaceCatalog.Problem> problems, Set<String> known) {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> files = Files.list(folder)) {
            files.map(file -> file.getFileName().toString())
                    .filter(name -> misnamed(name) || name.endsWith(".json") && !known.contains(name))
                    .sorted()
                    .forEach(name -> report(
                            problems, name, misnamed(name) ? MISNAMED : "there is no place with this file name"));
        } catch (IOException e) {
            log.error("Could not list the place files in " + folder, e);
        }
    }

    private void report(List<PlaceCatalog.Problem> problems, String file, String reason) {
        problems.add(new PlaceCatalog.Problem(file, reason));
        log.warn("Place file " + file + ": " + reason);
    }

    /** What one file gives. */
    private record Entry(Optional<PlaceSheet> place, Optional<PlaceSheet> main, SkyBody body, Optional<Realm> realm) {
        boolean isRealm() {
            return realm.isPresent()
                    || place.flatMap(PlaceSheet::realmPlayersMayEnter).isPresent();
        }
    }
}
