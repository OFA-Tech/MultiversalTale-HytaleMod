package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.danger.Zone;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.Season;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.ports.place.SkyFiles;
import net.ofatech.multiversaltale.domain.ports.place.ZoneFiles;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Reads the folders {@code sky_events}, {@code seasons} and {@code zones}. */
public final class JsonSkyFiles implements SkyFiles, ZoneFiles {

    private static final Set<String> EVENT_FIELDS = Set.of(
            "id", "name", "when", "chance", "places", "minutes", "weather", "rank", "warn", "kind", "atLeast", "moon",
            "seasons", "enabled");

    private final Path folder;
    private final Log log;

    /** @param folder the one that holds both folders */
    public JsonSkyFiles(Path folder, Log log) {
        this.folder = folder;
        this.log = log;
    }

    @Override
    public List<EntryChange<SkyEvent>> events() {
        return read("sky_events", JsonSkyFiles::event, this::warn);
    }

    @Override
    public List<EntryChange<SeasonSet>> seasons() {
        return read("seasons", JsonSkyFiles::seasonSet, this::warn);
    }

    @Override
    public List<PlaceCatalog.Problem> problems() {
        List<PlaceCatalog.Problem> problems = new ArrayList<>();
        BiConsumer<String, String> keep = (file, reason) -> problems.add(new PlaceCatalog.Problem(file, reason));
        read("sky_events", JsonSkyFiles::event, keep);
        read("seasons", JsonSkyFiles::seasonSet, keep);
        return problems;
    }

    @Override
    public SkyEvent event(String json) {
        SkyEvent event = event(PlaceFiles.parse(json)).apply(Optional.empty());
        PlaceSheetReader.check(event != null, "enabled must not be false here");
        return event;
    }

    @Override
    public List<EntryChange<Zone>> zones() {
        return read("zones", JsonSkyFiles::zone, this::warn);
    }

    @Override
    public List<PlaceCatalog.Problem> zoneProblems() {
        List<PlaceCatalog.Problem> problems = new ArrayList<>();
        read("zones", JsonSkyFiles::zone, (file, reason) -> problems.add(new PlaceCatalog.Problem(file, reason)));
        return problems;
    }

    @Override
    public Zone zone(String json) {
        Zone zone = zone(PlaceFiles.parse(json)).apply(Optional.empty());
        PlaceSheetReader.check(zone != null, "enabled must not be false here");
        return zone;
    }

    private void warn(String file, String reason) {
        log.warn(file + " is ignored: " + reason);
    }

    private <T> List<EntryChange<T>> read(
            String kind, Function<JsonObject, Function<Optional<T>, T>> reader, BiConsumer<String, String> wrong) {
        Path files = folder.resolve(kind);
        if (!Files.isDirectory(files)) {
            return List.of();
        }
        List<String> names;
        try (Stream<Path> listed = Files.list(files)) {
            names = listed.map(file -> file.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            wrong.accept(kind, "its files cannot be listed (" + e + ")");
            return List.of();
        }
        List<EntryChange<T>> changes = new ArrayList<>();
        for (String name : names) {
            if (PlaceFiles.misnamed(name)) {
                wrong.accept(kind + "/" + name, PlaceFiles.MISNAMED);
            } else if (name.endsWith(".json")) {
                try {
                    JsonObject entry = PlaceFiles.parse(Files.readString(files.resolve(name)));
                    changes.add(new EntryChange<>(name, PlaceSheetReader.idIn(entry, "id", "id"), reader.apply(entry)));
                } catch (IOException e) {
                    wrong.accept(kind + "/" + name, "it cannot be opened (" + e + ")");
                } catch (IllegalArgumentException e) {
                    wrong.accept(kind + "/" + name, e.getMessage());
                }
            }
        }
        return List.copyOf(changes);
    }

    private static Function<Optional<SkyEvent>, SkyEvent> event(JsonObject entry) {
        PlaceSheetReader.onlyKeys(entry, EVENT_FIELDS, "");
        String id = PlaceSheetReader.idIn(entry, "id", "id");
        Optional<String> name = given(entry, "name", value -> PlaceSheetReader.text(entry, "name", "name"));
        Optional<SkyMoment> when = given(entry, "when", value -> moment(entry));
        Optional<Double> chance = given(entry, "chance", value -> PlaceSheetReader.number(value, "chance"));
        Optional<Set<String>> places = given(entry, "places", JsonSkyFiles::places);
        Optional<Integer> minutes = given(entry, "minutes", value -> whole(value, "minutes"));
        // null or an empty text takes the weather away.
        Optional<Optional<String>> weather = given(
                entry,
                "weather",
                value -> value.isJsonNull()
                                || value.isJsonPrimitive()
                                        && value.getAsString().isEmpty()
                        ? Optional.empty()
                        : Optional.of(PlaceSheetReader.text(entry, "weather", "weather")));
        Optional<Integer> rank = given(entry, "rank", value -> whole(value, "rank"));
        Optional<Boolean> warn = given(entry, "warn", value -> PlaceSheetReader.flag(entry, "warn", "warn", true));
        Optional<String> kind = given(entry, "kind", value -> PlaceSheetReader.text(entry, "kind", "kind"));
        kind.ifPresent(wanted -> PlaceSheetReader.check(
                // Another mod's kind is added after the files are read.
                PlanetWeather.known(wanted)
                        || wanted.matches("[a-z0-9_]+:[a-z0-9_]+") && !wanted.startsWith("multiversaltale:"),
                "there is no weather kind " + wanted));
        Optional<Integer> atLeast = given(entry, "atLeast", value -> whole(value, "atLeast"));
        Optional<Set<MoonPhase>> moon = given(entry, "moon", JsonSkyFiles::phases);
        Optional<Set<String>> seasons = given(entry, "seasons", value -> texts(value, "seasons"));
        if (!PlaceSheetReader.flag(entry, "enabled", "enabled", true)) {
            return before -> null;
        }
        return before -> new SkyEvent(
                id,
                name.or(() -> before.map(SkyEvent::name)).orElseThrow(() -> missing("name")),
                when.or(() -> before.map(SkyEvent::when)).orElseThrow(() -> missing("when")),
                chance.or(() -> before.map(SkyEvent::chance)).orElse(1.0),
                places.or(() -> before.map(SkyEvent::places)).orElse(Set.of(SkyEvent.MAIN_WORLD)),
                minutes.or(() -> before.map(SkyEvent::minutes)).orElse(0),
                weather.orElseGet(() -> before.flatMap(SkyEvent::weather)),
                rank.or(() -> before.map(SkyEvent::rank)).orElse(0),
                warn.or(() -> before.map(SkyEvent::warn)).orElse(true),
                kind.or(() -> before.flatMap(SkyEvent::kind)),
                atLeast.or(() -> before.map(SkyEvent::atLeast)).orElse(0),
                moon.or(() -> before.map(SkyEvent::moon)).orElse(Set.of()),
                seasons.or(() -> before.map(SkyEvent::seasons)).orElse(Set.of()));
    }

    private static Function<Optional<SeasonSet>, SeasonSet> seasonSet(JsonObject entry) {
        PlaceSheetReader.onlyKeys(entry, Set.of("id", "seasons", "enabled"), "");
        if (!PlaceSheetReader.flag(entry, "enabled", "enabled", true)) {
            return before -> null;
        }
        List<Season> seasons = new ArrayList<>();
        for (JsonElement listed : PlaceSheetReader.list(entry.get("seasons"), "seasons")) {
            String field = "seasons[" + seasons.size() + "]";
            JsonObject season = PlaceSheetReader.object(listed, field);
            PlaceSheetReader.onlyKeys(season, Set.of("id", "name", "share", "crops"), field + ".");
            seasons.add(new Season(
                    PlaceSheetReader.text(season, "id", field + ".id"),
                    PlaceSheetReader.text(season, "name", field + ".name"),
                    PlaceSheetReader.number(season.get("share"), field + ".share"),
                    given(season, "crops", value -> PlaceSheetReader.number(value, field + ".crops"))
                            .orElse(1.0)));
        }
        SeasonSet set = new SeasonSet(PlaceSheetReader.idIn(entry, "id", "id"), seasons);
        return before -> set;
    }

    private static Function<Optional<Zone>, Zone> zone(JsonObject entry) {
        PlaceSheetReader.onlyKeys(
                entry, Set.of("id", "place", "area", "danger", "strength", "until", "hint", "enabled"), "");
        String id = PlaceSheetReader.idIn(entry, "id", "id");
        Optional<String> place = given(entry, "place", value -> PlaceSheetReader.text(entry, "place", "place"));
        Optional<Area> area = given(entry, "area", JsonSkyFiles::area);
        Optional<String> danger = given(entry, "danger", value -> PlaceSheetReader.text(entry, "danger", "danger"));
        Optional<Double> strength = given(entry, "strength", value -> PlaceSheetReader.number(value, "strength"));
        // null takes it away.
        Optional<Optional<String>> until = given(
                entry,
                "until",
                value -> value.isJsonNull()
                        ? Optional.empty()
                        : Optional.of(PlaceSheetReader.text(entry, "until", "until")));
        Optional<String> hint = given(entry, "hint", value -> PlaceSheetReader.text(entry, "hint", "hint"));
        if (!PlaceSheetReader.flag(entry, "enabled", "enabled", true)) {
            return before -> null;
        }
        return before -> new Zone(
                id,
                place.or(() -> before.map(Zone::place)).orElseThrow(() -> missing("place")),
                area.map(Area::box).orElseGet(() -> before.flatMap(Zone::box)),
                area.map(Area::biomes).orElseGet(() -> before.map(Zone::biomes).orElse(Set.of())),
                danger.or(() -> before.map(Zone::danger)).orElseThrow(() -> missing("danger")),
                strength.or(() -> before.map(Zone::strength)).orElseThrow(() -> missing("strength")),
                until.orElseGet(() -> before.flatMap(Zone::until)),
                hint.or(() -> before.flatMap(Zone::hint)));
    }

    private record Area(Optional<Zone.Box> box, Set<String> biomes) {}

    private static Area area(JsonElement value) {
        JsonObject area = PlaceSheetReader.object(value, "area");
        PlaceSheetReader.onlyKeys(area, Set.of("biomes", "from", "to"), "area.");
        Set<String> biomes = new HashSet<>();
        if (area.has("biomes")) {
            PlaceSheetReader.check(!area.has("from") && !area.has("to"), "area needs either biomes or from and to");
            for (JsonElement biome : PlaceSheetReader.list(area.get("biomes"), "area.biomes")) {
                PlaceSheetReader.check(
                        biome.isJsonPrimitive() && biome.getAsJsonPrimitive().isString(), "area.biomes needs texts");
                biomes.add(biome.getAsString());
            }
            return new Area(Optional.empty(), biomes);
        }
        return new Area(Optional.of(new Zone.Box(corner(area, "from"), corner(area, "to"))), biomes);
    }

    private static Vec corner(JsonObject area, String key) {
        String field = "area." + key;
        List<Integer> at = new ArrayList<>();
        for (JsonElement number : PlaceSheetReader.list(area.get(key), field)) {
            at.add(whole(number, field));
        }
        PlaceSheetReader.check(at.size() == 3, field + " needs three numbers: x, y, z");
        return new Vec(at.get(0), at.get(1), at.get(2));
    }

    private static SkyMoment moment(JsonObject entry) {
        String text = PlaceSheetReader.text(entry, "when", "when");
        List<String> known = Stream.of(SkyMoment.values())
                .map(moment -> moment.name().toLowerCase(Locale.ROOT))
                .toList();
        PlaceSheetReader.check(known.contains(text), "when must be one of " + String.join(", ", known));
        return SkyMoment.values()[known.indexOf(text)];
    }

    private static Set<String> places(JsonElement value) {
        return texts(value, "places");
    }

    private static Set<String> texts(JsonElement value, String field) {
        Set<String> texts = new HashSet<>();
        for (JsonElement text : PlaceSheetReader.list(value, field)) {
            PlaceSheetReader.check(
                    text.isJsonPrimitive() && text.getAsJsonPrimitive().isString(), field + " needs texts");
            texts.add(text.getAsString());
        }
        return texts;
    }

    private static Set<MoonPhase> phases(JsonElement value) {
        List<String> known = Stream.of(MoonPhase.values())
                .map(phase -> phase.name().toLowerCase(Locale.ROOT))
                .toList();
        Set<MoonPhase> phases = new HashSet<>();
        for (String text : texts(value, "moon")) {
            PlaceSheetReader.check(known.contains(text), "moon must name " + String.join(", ", known));
            phases.add(MoonPhase.values()[known.indexOf(text)]);
        }
        return phases;
    }

    private static int whole(JsonElement value, String field) {
        double number = PlaceSheetReader.number(value, field);
        PlaceSheetReader.check(number == (int) number, field + " must be a whole number");
        return (int) number;
    }

    private static <V> Optional<V> given(JsonObject entry, String field, Function<JsonElement, V> read) {
        return entry.has(field) ? Optional.of(read.apply(entry.get(field))) : Optional.empty();
    }

    private static IllegalArgumentException missing(String field) {
        return new IllegalArgumentException(field + " is missing, and no mod brings an entry with this id");
    }
}
