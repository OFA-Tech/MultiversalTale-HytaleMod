package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlaceFilesTest {

    private static final String ROCK = """
            {
              "id": "test:rock",
              "name": "places.rock.name",
              "world": { "terrain": "Rock", "weather": "Rock_Sky" },
              "gravity": { "value": 1.62, "unit": "m/s2", "source": "book" },
              "air": { "shares": { "O2": 0.2, "N2": 0.8 }, "source": "book" },
              "temperatureMin": { "value": 95, "unit": "K", "source": "book", "note": "equator" },
              "temperatureMax": { "value": 390, "unit": "K", "source": "book" },
              "pressure": { "unknown": "Nobody measured it" },
              "sources": { "book": { "url": "https://example.org/book", "checked": "2026-12-24" } }
            }
            """;

    @TempDir
    Path folder;

    private final RecordingLog log = new RecordingLog();

    @Test
    void readsAValueWithItsNoteAndSource() {
        Fact.Known<Double> lowest = known(only(load(ROCK)).temperatureMin());

        assertThat(lowest.value()).isEqualTo(95);
        assertThat(lowest.note()).isEqualTo("equator");
        assertThat(lowest.source().orElseThrow().url()).isEqualTo("https://example.org/book");
    }

    @Test
    void readsTheSharesOfTheAir() {
        assertThat(known(only(load(ROCK)).air()).value()).isEqualTo(Map.of("O2", 0.2, "N2", 0.8));
    }

    @Test
    void unknownStaysUnknownWithItsReason() {
        assertThat(only(load(ROCK)).pressure()).isEqualTo(new Fact.Unknown<Double>("Nobody measured it"));
    }

    @Test
    void aMissingFieldIsUnknown() {
        assertThat(only(load(ROCK)).sunlight()).isInstanceOf(Fact.Unknown.class);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            id             | "Rock"
            id             | null
            name           | ""
            world          | { "terrain": "Rock" }
            world          | "Rock"
            gravity        | 1.62
            gravity        | { "value": 0, "unit": "m/s2", "source": "book" }
            gravity        | { "value": 1e999, "unit": "m/s2", "source": "book" }
            gravity        | { "value": "1.62", "unit": "m/s2", "source": "book" }
            gravity        | { "value": 1.62, "unit": "g", "source": "book" }
            gravity        | { "value": 1.62, "unit": "m/s2" }
            gravity        | { "value": 1.62, "unit": "m/s2", "source": "rumour" }
            gravity        | { "value": 1.62, "unit": "m/s2", "source": "book", "unknown": "both" }
            gravity        | { "value": 1.62, "unit": "m/s2", "source": "book", "nota": "typo" }
            gravity        | { "unknown": " " }
            pressure       | { "value": -1, "unit": "Pa", "source": "book" }
            dayLength      | { "value": 0, "unit": "earth days", "source": "book" }
            temperatureMin | { "value": 400, "unit": "K", "source": "book" }
            air            | { "shares": { "O2": 0.7, "N2": 0.7 }, "source": "book" }
            air            | { "shares": { "O2": -0.1 }, "source": "book" }
            air            | { "shares": {}, "source": "book" }
            gravty         | { "unknown": "typo" }
            sources        | { "book": { "url": "example.org", "checked": "2026-12-24" } }
            sources        | { "book": { "url": "https://example.org", "checked": "yesterday" } }
            """)
    void aWrongFieldTurnsThePlaceOffAndIsNamed(String field, String value) {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.add(field, JsonParser.parseString(value));

        PlaceCatalog loaded = load(sheet.toString());

        assertThat(loaded.places()).isEmpty();
        assertThat(loaded.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.file()).isEqualTo("rock.json");
            assertThat(problem.reason()).contains(field);
        });
        assertThat(log.contains("rock.json")).isTrue();
    }

    @Test
    void oneBrokenFileNeverStopsTheOthers() {
        Map<String, String> shipped = new LinkedHashMap<>();
        shipped.put("broken.json", "{ this is not");
        shipped.put("list.json", "[]");
        shipped.put("empty.json", "");
        shipped.put("rock.json", ROCK);

        PlaceCatalog loaded = new PlaceFiles(shipped, folder, log).load();

        assertThat(loaded.places()).extracting(PlaceSheet::id).containsExactly("test:rock");
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::file)
                .containsExactly("broken.json", "list.json", "empty.json");
    }

    @Test
    void anAdminsFileChangesOnlyWhatItNames() throws IOException {
        admin("rock.json", """
                { "gravity": { "value": 3, "unit": "m/s2" } }
                """);

        PlaceSheet rock = only(load(ROCK));

        assertThat(known(rock.gravity()).value()).isEqualTo(3);
        assertThat(known(rock.gravity()).source()).isEmpty();
        assertThat(known(rock.temperatureMin()).source()).isPresent();
    }

    @Test
    void aCopiedFileWithAChangedNumberDoesNotKeepTheOriginalSource() throws IOException {
        admin("rock.json", ROCK.replace("1.62", "3"));

        PlaceSheet rock = only(load(ROCK));

        assertThat(known(rock.gravity()).source()).isEmpty();
        assertThat(known(rock.temperatureMin()).source()).isPresent();
    }

    @Test
    void anAdminCanNameTheirOwnSource() throws IOException {
        admin("rock.json", """
                {
                  "gravity": { "value": 3, "unit": "m/s2", "source": "mine" },
                  "sources": { "mine": { "url": "https://example.org/mine", "checked": "2026-12-25" } }
                }
                """);

        assertThat(known(only(load(ROCK)).gravity()).source().orElseThrow().id())
                .isEqualTo("mine");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            { "gravity": { "value": -3, "unit": "m/s2" } }
            { "id": "test:other" }
            { "sources": { "book": { "url": "https://example.org/other", "checked": "2026-12-24" } } }
            not json
            """)
    void aWrongAdminFileLeavesTheOriginal(String text) throws IOException {
        admin("rock.json", text);

        PlaceCatalog loaded = load(ROCK);

        assertThat(known(only(loaded).gravity()).value()).isEqualTo(1.62);
        assertThat(loaded.problems()).hasSize(1);
    }

    @Test
    void anAdminFileForNoKnownPlaceIsReported() throws IOException {
        admin("rokc.json", "{}");

        PlaceCatalog loaded = load(ROCK);

        assertThat(loaded.places()).hasSize(1);
        assertThat(loaded.problems()).extracting(PlaceCatalog.Problem::file).containsExactly("rokc.json");
    }

    @Test
    void aFolderThatIsNotThereIsFine() {
        PlaceCatalog loaded = new PlaceFiles(Map.of("rock.json", ROCK), folder.resolve("none"), log).load();

        assertThat(loaded.places()).hasSize(1);
        assertThat(loaded.problems()).isEmpty();
    }

    @Test
    void theShippedMoonHasASourceForEveryNumber() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.problems()).isEmpty();
        PlaceSheet moon = only(loaded);
        assertThat(moon.id()).isEqualTo("multiversaltale:moon");
        List<Fact<?>> facts = facts(moon).toList();
        assertThat(facts)
                .filteredOn(Fact.Known.class::isInstance)
                .hasSize(6)
                .allSatisfy(fact -> assertThat(((Fact.Known<?>) fact).source()).isPresent());
        assertThat(moon.air()).isInstanceOf(Fact.Unknown.class);
        assertThat(moon.radiation()).isInstanceOf(Fact.Unknown.class);
        assertThat(known(moon.gravity()).value()).isEqualTo(1.62);
        assertThat(known(moon.dayLength()).value()).isEqualTo(29.53);
    }

    private static Stream<Fact<?>> facts(PlaceSheet sheet) {
        return Stream.of(
                sheet.gravity(),
                sheet.pressure(),
                sheet.air(),
                sheet.temperatureMin(),
                sheet.temperatureMax(),
                sheet.sunlight(),
                sheet.dayLength(),
                sheet.radiation());
    }

    private PlaceCatalog load(String rock) {
        return new PlaceFiles(Map.of("rock.json", rock), folder, log).load();
    }

    private void admin(String name, String text) throws IOException {
        Files.writeString(folder.resolve(name), text);
    }

    private static PlaceSheet only(PlaceCatalog loaded) {
        assertThat(loaded.places()).hasSize(1);
        return loaded.places().getFirst();
    }

    private static <T> Fact.Known<T> known(Fact<T> fact) {
        assertThat(fact).isInstanceOf(Fact.Known.class);
        return (Fact.Known<T>) fact;
    }
}
