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
import java.util.function.Function;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.model.sky.Season;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.ports.place.SkyFiles;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Reads the folders {@code sky_events} and {@code seasons}. */
public final class JsonSkyFiles implements SkyFiles {

    private static final Set<String> EVENT_FIELDS =
            Set.of("id", "name", "when", "chance", "places", "minutes", "weather", "rank", "warn");

    private final Path folder;
    private final Log log;

    /** @param folder the one that holds both folders */
    public JsonSkyFiles(Path folder, Log log) {
        this.folder = folder;
        this.log = log;
    }

    @Override
    public List<EntryChange<SkyEvent>> events() {
        return read("sky_events", JsonSkyFiles::event);
    }

    @Override
    public List<EntryChange<SeasonSet>> seasons() {
        return read("seasons", JsonSkyFiles::seasonSet);
    }

    private <T> List<EntryChange<T>> read(String kind, Function<JsonObject, Function<Optional<T>, T>> reader) {
        Path files = folder.resolve(kind);
        if (!Files.isDirectory(files)) {
            return List.of();
        }
        List<String> names;
        try (Stream<Path> listed = Files.list(files)) {
            names = listed.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".json"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            log.error("Could not list the files in " + files, e);
            return List.of();
        }
        List<EntryChange<T>> changes = new ArrayList<>();
        for (String name : names) {
            try {
                JsonObject entry = PlaceFiles.parse(Files.readString(files.resolve(name)));
                changes.add(new EntryChange<>(name, PlaceSheetReader.idIn(entry, "id", "id"), reader.apply(entry)));
            } catch (IOException e) {
                log.warn(kind + "/" + name + " is ignored: it cannot be opened (" + e + ")");
            } catch (IllegalArgumentException e) {
                log.warn(kind + "/" + name + " is ignored: " + e.getMessage());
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
        Optional<String> weather = given(entry, "weather", value -> PlaceSheetReader.text(entry, "weather", "weather"));
        Optional<Integer> rank = given(entry, "rank", value -> whole(value, "rank"));
        Optional<Boolean> warn = given(entry, "warn", value -> PlaceSheetReader.flag(entry, "warn", "warn", true));
        return before -> new SkyEvent(
                id,
                name.or(() -> before.map(SkyEvent::name)).orElseThrow(() -> missing("name")),
                when.or(() -> before.map(SkyEvent::when)).orElseThrow(() -> missing("when")),
                chance.or(() -> before.map(SkyEvent::chance)).orElse(1.0),
                places.or(() -> before.map(SkyEvent::places)).orElse(Set.of(SkyEvent.MAIN_WORLD)),
                minutes.or(() -> before.map(SkyEvent::minutes)).orElse(0),
                weather.or(() -> before.flatMap(SkyEvent::weather)),
                rank.or(() -> before.map(SkyEvent::rank)).orElse(0),
                warn.or(() -> before.map(SkyEvent::warn)).orElse(true));
    }

    private static Function<Optional<SeasonSet>, SeasonSet> seasonSet(JsonObject entry) {
        PlaceSheetReader.onlyKeys(entry, Set.of("id", "seasons"), "");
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

    private static SkyMoment moment(JsonObject entry) {
        String text = PlaceSheetReader.text(entry, "when", "when");
        List<String> known = Stream.of(SkyMoment.values())
                .map(moment -> moment.name().toLowerCase(Locale.ROOT))
                .toList();
        PlaceSheetReader.check(known.contains(text), "when must be one of " + String.join(", ", known));
        return SkyMoment.values()[known.indexOf(text)];
    }

    private static Set<String> places(JsonElement value) {
        Set<String> places = new HashSet<>();
        for (JsonElement place : PlaceSheetReader.list(value, "places")) {
            PlaceSheetReader.check(
                    place.isJsonPrimitive() && place.getAsJsonPrimitive().isString(), "places needs texts");
            places.add(place.getAsString());
        }
        return places;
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
