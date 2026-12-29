package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Exposure;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceRules;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseLimits;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.fakes.Lang;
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

    @Test
    void aBodyThatWouldTouchWhatItCirclesLosesItsOrbit() {
        String sun = SUN.replace(
                "{ \"unknown\": \"Nobody measured it\" }",
                "{ \"value\": 1000, \"unit\": \"km\", \"source\": \"book\" }, \"sources\": { \"book\": { \"url\": \"https://example.org/book\", \"checked\": \"2026-12-24\" } }");

        PlaceCatalog loaded = load(orbiting("test:rock", "test:sun"), sun);

        assertThat(body(loaded, "test:rock").orbit()).isEmpty();
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .anyMatch(r -> r.contains("orbit.distance"));
    }

    @Test
    void theEarthCirclesOnlyTheSunAndTheMoonOnlyTheEarth() throws IOException {
        admin("earth.json", "{ \"orbit\": { \"around\": \"multiversaltale:moon\" } }");
        admin("moon.json", "{ \"orbit\": { \"around\": \"multiversaltale:sun\" } }");

        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(body(loaded, "multiversaltale:earth").orbit()).isEmpty();
        assertThat(body(loaded, "multiversaltale:moon").orbit()).isEmpty();
        assertThat(loaded.problems()).extracting(PlaceCatalog.Problem::file).contains("earth.json", "moon.json");
    }

    @Test
    void aFileThatIsNotReadBecauseOfItsNameIsReported() throws IOException {
        admin("rock.json.txt", "{}");
        admin("other.JSON", "{}");
        admin("notes.txt", "a note");

        PlaceCatalog loaded = load(ROCK);

        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::file)
                .containsExactlyInAnyOrder("rock.json.txt", "other.JSON");
    }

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
            gravity        | { "unknown": " " }
            pressure       | { "value": -1, "unit": "Pa", "source": "book" }
            dayLength      | { "value": 0, "unit": "earth days", "source": "book" }
            temperatureMin | { "value": 400, "unit": "K", "source": "book" }
            air            | { "shares": { "O2": 0.7, "N2": 0.7 }, "source": "book" }
            air            | { "shares": { "O2": -0.1 }, "source": "book" }
            air            | { "shares": {}, "source": "book" }
            pressure       | { "value": 0, "unit": "Pa", "rule": "" }
            pressure       | { "value": 0, "unit": "Pa", "rule": "ours", "source": "book" }
            pressure       | { "value": 0, "unit": "Pa", "rule": "ours", "note": "two texts" }
            floating       | "yes"
            bodies         | {}
            bodies         | [ "test:moon" ]
            bodies         | [ { "place": "moon", "position": [0, 0, 0], "radius": 64 } ]
            bodies         | [ { "place": "test:moon", "position": [0, 0], "radius": 64 } ]
            bodies         | [ { "place": "test:moon", "position": [0, 0, "0"], "radius": 64 } ]
            bodies         | [ { "place": "test:moon", "position": [0, 0, 0], "radius": 0 } ]
            radius         | { "value": 0, "unit": "km", "source": "book" }
            rotationPeriod | { "value": -1, "unit": "earth days", "source": "book" }
            axisTilt       | { "value": 181, "unit": "degrees", "source": "book" }
            starlight      | { "cold": 9000, "heat": 4000, "full": 18000 }
            starlight      | { "cold": 4000, "heat": 9000 }
            seasons        | "spring"
            place          | "no"
            place          | false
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

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            gravty     | { "value": 3 } | gravty              | { "value": 3 }
            mymod:tier | 3              | mymod:tier          | 3
            mymod:none | null           | mymod:none          | null
            world      | { "terrain": "Rock", "weather": "Rock_Sky", "music": "calm" } | world.music | "calm"
            gravity    | { "value": 1.62, "unit": "m/s2", "source": "book", "nota": "typo" } | gravity.nota | "typo"
            sunlight   | { "unknown": "Nobody measured it", "since": 1969 } | sunlight.since | 1969
            air        | { "shares": { "O2": 0.2 }, "source": "book", "smell": "dust" } | air.smell | "dust"
            orbit      | { "around": "test:sun", "speed": 5 } | orbit.speed | 5
            orbit      | { "around": "test:sun", "tilt": { "unknown": "?", "axis": "z" } } | orbit.tilt.axis | "z"
            radius     | { "unknown": "Nobody measured it", "mymod:guess": 7 } | radius.mymod:guess | 7
            bodies     | [ { "place": "test:moon", "position": [0, 0, 0], "radius": 64, "size": 1 } ] | bodies[0].size | 1
            sources    | { "book": { "url": "https://example.org", "checked": "2026-12-24", "page": 4 } } | sources.book.page | 4
            """)
    void aFieldWeDoNotKnowIsKeptAndNamed(String field, String value, String path, String kept) {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.add(field, JsonParser.parseString(value));

        PlaceCatalog loaded = load(sheet.toString(), SUN);

        assertThat(loaded.places()).hasSize(1);
        assertThat(loaded.places().getFirst().extras())
                .containsExactly(Map.entry(path, JsonParser.parseString(kept).toString()));
        assertThat(loaded.places().getFirst().extra(path)).isPresent();
        assertThat(loaded.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.file()).isEqualTo("rock.json");
            assertThat(problem.reason()).startsWith(path + " ");
        });
        assertThat(log.contains(path)).isTrue();
    }

    @Test
    void aFieldOfAnotherModIsNotCalledUseless() {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.addProperty("mymod:tier", 3);
        sheet.addProperty("gravty", 3);

        assertThat(load(sheet.toString()).problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactlyInAnyOrder(
                        "mymod:tier is not one of our fields. It is kept for the mod that uses it",
                        "gravty is not a field we know. It is kept but does nothing");
    }

    @Test
    void aBodyThatIsNoPlaceKeepsFieldsWeDoNotKnow() {
        PlaceCatalog loaded = load(ROCK, SUN.replace("\"place\"", "\"mymod:heat\": 5, \"place\""));

        assertThat(body(loaded, "test:sun").extras()).containsExactly(Map.entry("mymod:heat", "5"));
        assertThat(body(loaded, "test:sun").withoutOrbit().extras()).hasSize(1);
        assertThat(loaded.problems()).hasSize(1);
    }

    @Test
    void anAdminsFileAddsAndChangesFieldsWeDoNotKnowAsTheyAreWritten() throws IOException {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.addProperty("mymod:tier", 3);
        admin("rock.json", """
                { "mymod:tier": 4,
                  "mymod:ore": { "source": "book", "rule": "mine" },
                  "orbit": { "around": "test:sun", "mymod:path": { "source": "book" } } }
                """);

        PlaceCatalog loaded = load(sheet.toString(), SUN);

        PlaceSheet rock = loaded.places().getFirst();
        assertThat(rock.extra("mymod:tier")).contains("4");
        assertThat(rock.extra("mymod:ore")).contains("{\"source\":\"book\",\"rule\":\"mine\"}");
        assertThat(rock.extra("orbit.mymod:path")).contains("{\"source\":\"book\"}");
        assertThat(loaded.problems()).as("each field is named once").hasSize(3);
    }

    @Test
    void anAdminsFileThatIsIgnoredAddsNothing() throws IOException {
        admin("rock.json", """
                { "mymod:tier": 4, "gravity": 3 }
                """);

        PlaceCatalog loaded = load(ROCK);

        assertThat(only(loaded).extras()).isEmpty();
        assertThat(loaded.problems())
                .singleElement()
                .satisfies(problem -> assertThat(problem.reason()).contains("gravity"));
    }

    @Test
    void aGameRuleIsKeptApartFromAMeasuredValue() {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.add("pressure", JsonParser.parseString("""
                { "value": 0, "unit": "Pa", "rule": "We count it as none" }
                """));

        PlaceSheet rock = only(load(sheet.toString()));

        assertThat(known(rock.pressure()))
                .isEqualTo(new Fact.Known<>(0.0, "We count it as none", Optional.empty(), true));
        assertThat(known(rock.gravity()).gameRule()).isFalse();
    }

    @Test
    void aCopiedGameRuleWithAChangedNumberIsTheAdminsOwn() throws IOException {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.add("pressure", JsonParser.parseString("""
                { "value": 0, "unit": "Pa", "rule": "We count it as none" }
                """));
        admin("rock.json", """
                { "pressure": { "value": 50, "unit": "Pa", "rule": "We count it as none" } }
                """);

        Fact.Known<Double> pressure = known(only(load(sheet.toString())).pressure());

        assertThat(pressure).isEqualTo(new Fact.Known<>(50.0, "", Optional.empty()));
    }

    @Test
    void aPlaceDoesNotFloatAndHasNoBodiesUnlessItSaysSo() {
        PlaceSheet rock = only(load(ROCK));

        assertThat(rock.floating()).isFalse();
        assertThat(rock.bodies()).isEmpty();
    }

    @Test
    void readsFloatingAndTheBodies() {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.addProperty("floating", true);
        sheet.add("bodies", JsonParser.parseString("""
                [ { "place": "test:moon", "position": [1, -2, 3.5], "radius": 64 } ]
                """));

        PlaceSheet rock = only(load(sheet.toString()));

        assertThat(rock.floating()).isTrue();
        assertThat(rock.bodies()).containsExactly(new Body("test:moon", new Vec(1, -2, 3.5), 64));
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
    void aSheetThatIsOffNamesItsPlaceWhereItCanBeRead() {
        Map<String, String> shipped = new LinkedHashMap<>();
        shipped.put("bad.json", "{ \"id\": \"test:bad\" }");
        shipped.put("broken.json", "{ this is not");

        assertThat(new PlaceFiles(shipped, folder, log).load().problems())
                .extracting(PlaceCatalog.Problem::place)
                .containsExactly(Optional.of("test:bad"), Optional.empty());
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
    void theShippedMoonKeepsItsHeatAndCold() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        for (String id : List.of("multiversaltale:moon")) {
            PlaceSheet place = shipped(loaded, id);
            for (boolean inSun : List.of(true, false)) {
                Exposure here = Exposure.of(
                        place.pressure(),
                        Air.of(place.pressure(), place.air()),
                        place.temperatureMin(),
                        place.temperatureMax(),
                        place.sunlight(),
                        place.radiation(),
                        inSun,
                        false);
                assertThat(here.strength(Danger.HEAT) > 0.9).as(id).isEqualTo(inSun);
                assertThat(here.strength(Danger.COLD) > 0.9).as(id).isEqualTo(!inSun);
            }
        }
    }

    @Test
    void onlyTheShippedMoonHasMeteorsAboutOnceAMoonDay() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.places())
                .filteredOn(place -> !place.planetWeather().isEmpty())
                .extracting(PlaceSheet::id)
                .containsExactly("multiversaltale:moon");
        PlaceSheet moon = shipped(loaded, "multiversaltale:moon");
        // A Moon day on Balanced, the default, is 5.43 of the days the sky counts.
        double moonDay = PlaceRules.of(moon.gravity(), moon.dayLength(), Realism.BALANCED)
                .dayScale();
        assertThat(moon.planetWeather())
                .singleElement()
                .isEqualTo(new PlanetWeather(PlanetWeather.METEORS, 5.43, 60, 1, Optional.empty()));
        assertThat(moonDay).isCloseTo(5.43, within(0.01));
    }

    @Test
    void theShippedMarsHasASourceForEveryNumberAndItsTwoMoons() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.problems()).isEmpty();
        PlaceSheet mars = shipped(loaded, "multiversaltale:mars");
        assertThat(mars.planetWeather()).isEmpty();
        assertThat(facts(mars).toList()).allSatisfy(fact -> {
            assertThat(fact).isInstanceOf(Fact.Known.class);
            assertThat(((Fact.Known<?>) fact).source()).isPresent();
        });
        assertThat(known(mars.gravity()).value()).isEqualTo(3.73);
        assertThat(known(mars.pressure()).value()).isEqualTo(636);
        assertThat(known(mars.radiation()).value()).isEqualTo(0.67);
        assertThat(known(mars.dayLength()).value()).isEqualTo(1.0275);
        assertThat(known(mars.temperatureMin()).value()).isEqualTo(184);
        assertThat(known(mars.temperatureMax()).value()).isEqualTo(242);
        assertThat(known(mars.sunlight()).value()).isEqualTo(586.2);
        assertThat(loaded.sky())
                .filteredOn(body -> List.of("multiversaltale:mars", "multiversaltale:phobos", "multiversaltale:deimos")
                        .contains(body.id()))
                .extracting(
                        SkyBody::id,
                        body -> known(body.radius()).value(),
                        body -> known(body.orbit().orElseThrow().distance()).value(),
                        body -> known(body.orbit().orElseThrow().period()).value(),
                        body -> known(body.orbit().orElseThrow().tilt()).value())
                .containsExactlyInAnyOrder(
                        tuple("multiversaltale:mars", 3396.2, 227_956_000.0, 686.98, 1.848),
                        tuple("multiversaltale:phobos", 11.2, 9378.0, 0.31891, 1.08),
                        tuple("multiversaltale:deimos", 6.3, 23459.0, 1.26244, 1.79));
        assertThat(loaded.sky())
                .filteredOn(body -> body.id().equals("multiversaltale:mars"))
                .extracting(body -> known(body.axisTilt()).value())
                .containsExactly(25.19);
        assertThat(loaded.sky())
                .filteredOn(body -> body.orbit()
                        .map(orbit -> orbit.around().equals("multiversaltale:mars") && orbit.facesParent())
                        .orElse(false))
                .extracting(SkyBody::id)
                .containsExactlyInAnyOrder("multiversaltale:phobos", "multiversaltale:deimos");
    }

    @Test
    void marsCirclesOnlyTheSunAndItsMoonsOnlyMars() throws IOException {
        for (String name : List.of("mars", "phobos", "deimos")) {
            admin(name + ".json", "{ \"orbit\": { \"around\": \"multiversaltale:earth\" } }");
        }

        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.problems())
                .hasSize(3)
                .allSatisfy(problem -> assertThat(problem.reason()).contains("orbit.around must be"));
    }

    @Test
    void theShippedMoonHasASourceForEveryNumber() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.problems()).isEmpty();
        PlaceSheet moon = shipped(loaded, "multiversaltale:moon");
        List<Fact<?>> facts = facts(moon).toList();
        assertThat(facts)
                .filteredOn(Fact.Known.class::isInstance)
                .hasSize(6)
                .allSatisfy(fact -> assertThat(((Fact.Known<?>) fact).source()).isPresent());
        assertThat(moon.air()).isInstanceOf(Fact.Unknown.class);
        assertThat(moon.radiation()).isInstanceOf(Fact.Unknown.class);
        assertThat(known(moon.gravity()).value()).isEqualTo(1.62);
        assertThat(known(moon.dayLength()).value()).isEqualTo(29.53);
        assertThat(known(moon.temperatureMin()).value()).isEqualTo(95);
        assertThat(known(moon.temperatureMax()).value()).isEqualTo(390);
        assertThat(known(moon.pressure()).value()).isEqualTo(3e-10);
    }

    @Test
    void marsAndOpenSpaceShipWithoutSeasons() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.sky())
                .filteredOn(body ->
                        body.id().equals("multiversaltale:mars") || body.id().equals("multiversaltale:open_space"))
                .hasSize(2)
                .allSatisfy(body -> assertThat(body.seasons()).isEmpty());
    }

    @Test
    void theShippedOpenSpaceIsNearTheMoonAndNamesWhereEveryNumberComesFrom() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        PlaceSheet space = shipped(loaded, "multiversaltale:open_space");
        assertThat(space.floating()).isTrue();
        // Players see a night; sunlight, heat and solar power count the day.
        assertThat(space.sky()).contains(net.ofatech.multiversaltale.domain.model.place.FixedSky.DAY);
        assertThat(space.starlight()).isEqualTo(new Starlight(4000, 9000, 18_000));
        assertThat(space.bodies()).containsExactly(new Body("multiversaltale:moon", new Vec(0, 0, 0), 64));
        assertThat(facts(space))
                .filteredOn(Fact.Known.class::isInstance)
                .hasSize(3)
                .allSatisfy(fact -> {
                    Fact.Known<?> known = (Fact.Known<?>) fact;
                    assertThat(known.gameRule() || known.source().isPresent()).isTrue();
                });
        assertThat(known(space.pressure()).gameRule()).isTrue();
        assertThat(space.radiation()).isInstanceOf(Fact.Unknown.class);
        assertThat(Air.of(space.pressure(), space.air())).isEqualTo(Air.NOT_BREATHABLE);
    }

    @Test
    void aSheetSetsItsOwnStarlightBorders() {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        assertThat(only(load(sheet.toString())).starlight()).isEqualTo(Starlight.DEFAULT);

        sheet.add("starlight", JsonParser.parseString("{ \"cold\": 1, \"heat\": 2, \"full\": 3 }"));

        assertThat(only(load(sheet.toString())).starlight()).isEqualTo(new Starlight(1, 2, 3));
    }

    @Test
    void readsTheOrbitOfAPlace() {
        SkyBody rock = body(load(orbiting("test:rock", "test:sun"), SUN), "test:rock");

        Orbit orbit = rock.orbit().orElseThrow();
        assertThat(orbit.around()).isEqualTo("test:sun");
        assertThat(known(orbit.distance()).value()).isEqualTo(1000);
        assertThat(known(orbit.distance()).source()).isPresent();
        assertThat(orbit.period()).isEqualTo(new Fact.Unknown<Double>("Nobody measured it"));
        assertThat(orbit.tilt()).isInstanceOf(Fact.Unknown.class);
        assertThat(orbit.facesParent()).isTrue();
        assertThat(rock.seasons()).contains("test:two_seasons");
        assertThat(known(rock.axisTilt()).value()).isEqualTo(12);
    }

    private static String veil(String in, String realm) {
        return "{ \"id\": \"test:veil\", \"name\": \"places.veil.name\", \"place\": false, \"in\": \"" + in
                + "\", \"realm\": " + realm + " }";
    }

    @Test
    void aSheetWithARealmIsALayerOfItsWorldWithTheOwnersDefaults() {
        PlaceCatalog loaded = load(ROCK, veil("test:rock", "{}"));

        assertThat(loaded.problems()).isEmpty();
        assertThat(loaded.places()).extracting(PlaceSheet::id).containsExactly("test:rock");
        Realm realm = loaded.realms().getFirst();
        assertThat(realm.id()).isEqualTo("test:veil");
        assertThat(realm.name()).isEqualTo("places.veil.name");
        assertThat(realm.world()).isEqualTo("test:rock");
        assertThat(realm.stayOnDeath()).isFalse();
        assertThat(realm.useBlocks()).isFalse();
        for (Realm.Channel channel : Realm.Channel.values()) {
            assertThat(realm.crossing(channel)).as(channel.field()).isEqualTo(Realm.Crossing.NONE);
        }
    }

    @Test
    void aSheetNamesWhoMayWatchByUuid() {
        UUID ana = UUID.fromString("0b0c6a3e-3a2f-4a55-9f0e-1f2a3b4c5d6e");

        PlaceCatalog loaded = load(ROCK, veil("test:rock", "{ \"watchers\": [\"" + ana + "\"] }"));

        assertThat(loaded.problems()).isEmpty();
        assertThat(loaded.realms().getFirst().watchers()).containsExactly(PlayerId.of(ana));
    }

    @Test
    void aRealmIsNoBodyInTheSkyAndWhatNamesItIsToldSo() {
        PlaceCatalog loaded = load(
                ROCK,
                veil("test:rock", "{}"),
                "{ \"id\": \"test:moth\", \"name\": \"n\", \"place\": false, \"in\": \"test:veil\" }",
                orbiting("test:gnat", "test:veil").replace("\"Rock_Sky\"", "\"Gnat_Sky\""));

        assertThat(loaded.realms()).extracting(Realm::id).containsExactly("test:veil");
        assertThat(loaded.sky()).extracting(SkyBody::id).doesNotContain("test:veil");
        assertThat(body(loaded, "test:moth").declaredIn()).isEmpty();
        assertThat(body(loaded, "test:gnat").orbit()).isEmpty();
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactlyInAnyOrder(
                        "its \"in\" is ignored: in names test:veil, which is a realm and no body",
                        "its orbit is ignored: orbit.around names test:veil, which is a realm and no body");
    }

    @Test
    void aRealmSaysWhatCrossesAndWhetherDeathKeepsYouThere() {
        Realm realm = load(
                        ROCK,
                        veil(
                                "test:rock",
                                "{ \"seeing\": \"in\", \"chat\": \"both\", \"voice\": \"out\", \"useBlocks\": true,"
                                        + " \"collision\": \"both\", \"creaturesAndItems\": \"both\", \"stayOnDeath\": true }"))
                .realms()
                .getFirst();

        assertThat(realm.crossing(Realm.Channel.SEEING)).isEqualTo(Realm.Crossing.IN);
        assertThat(realm.crossing(Realm.Channel.CHAT)).isEqualTo(Realm.Crossing.BOTH);
        assertThat(realm.crossing(Realm.Channel.VOICE)).isEqualTo(Realm.Crossing.OUT);
        assertThat(realm.useBlocks()).isTrue();
        assertThat(realm.crossing(Realm.Channel.HITTING)).isEqualTo(Realm.Crossing.NONE);
        assertThat(realm.stayOnDeath()).isTrue();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{\"sounds\": \"none\"}|realm.sounds is not separated until seen in game",
                "{\"systemMessages\": \"in\"}|realm.systemMessages is not separated until seen in game",
                "{\"collision\": \"none\"}|realm.collision is not separated until seen in game",
                "{\"creatureNotice\": \"out\"}|realm.creatureNotice is not separated until seen in game",
                "{\"walkOverPickup\": \"none\"}|realm.walkOverPickup is not separated until seen in game",
                "{\"weather\": \"none\"}|realm.weather is not separated until seen in game",
                "{\"creaturesAndItems\": \"none\"}|realm.creaturesAndItems is not separated until seen in game",
                "{\"creaturesAndItems\": \"in\"}|realm.creaturesAndItems is not separated until seen in game",
                "{\"creaturesAndItems\": \"out\"}|realm.creaturesAndItems is not separated until seen in game",
                "{\"chat\": \"never\"}|realm.chat must be both, in, out or none",
                "{\"watchers\": \"Ana\"}|realm.watchers must be a list of player UUIDs",
                "{\"watchers\": [\"Ana\"]}|realm.watchers must be a list of player UUIDs",
                "{\"watchers\": [7]}|realm.watchers must be a list of player UUIDs",
                "{\"useBlocks\": \"in\"}|realm.useBlocks must be true or false",
                "{\"stayOnDeath\": \"yes\"}|realm.stayOnDeath must be true or false",
            })
    void aRealmThatClaimsWhatItCannotIsNotRead(String realm, String reason) {
        PlaceCatalog loaded = load(ROCK, veil("test:rock", realm));

        assertThat(loaded.realms()).isEmpty();
        assertThat(loaded.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.file()).isEqualTo("sun.json");
            assertThat(problem.reason()).contains(reason);
        });
    }

    @Test
    void aRealmHasNoWorldOfItsOwnAndNothingButItsRules() {
        for (String extra : List.of(
                "\"world\": { \"terrain\": \"A\", \"weather\": \"B\" }",
                "\"gravity\": { \"unknown\": \"no\" }",
                "\"radius\": { \"unknown\": \"no\" }")) {
            PlaceCatalog loaded =
                    load(ROCK, SUN, veil("test:rock", "{}").replace("\"place\":", extra + ", \"place\":"));

            assertThat(loaded.realms()).as(extra).isEmpty();
            assertThat(loaded.problems()).as(extra).isNotEmpty();
        }
        PlaceCatalog place = load(ROCK.replace("\"name\":", "\"place\": false, \"realm\": {}, \"name\":"));
        assertThat(place.realms()).isEmpty();
        assertThat(place.places()).isEmpty();
        assertThat(place.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactly("this place is off: world does not belong in a file with \"realm\"");
    }

    @Test
    void aRealmThatForgetsItHasNoWorldIsToldSo() {
        PlaceCatalog loaded = load(ROCK, veil("test:rock", "{}").replace("\"place\": false, ", ""));

        assertThat(loaded.realms()).isEmpty();
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .singleElement()
                .asString()
                .contains("realm needs \"place\": false");
    }

    private static String ownLand(String place, String realm) {
        return place.replace("\"name\":", "\"realm\": " + realm + ", \"name\":");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{}|false|false",
                "{\"playersMayEnter\": false}|false|false",
                "{\"playersMayEnter\": true}|true|false",
                "{\"portal\": true}|false|true",
                "{\"playersMayEnter\": true, \"portal\": true}|true|true"
            })
    void ownLandKeepsItsWorldAndPlaceRules(String rules, boolean playersMayEnter, boolean portal) {
        PlaceCatalog loaded = load(ownLand(ROCK, rules));

        assertThat(loaded.problems()).isEmpty();
        assertThat(loaded.sky()).isEmpty();
        assertThat(loaded.realms()).isEmpty();
        PlaceSheet place = only(loaded);
        assertThat(place.worldName()).isEqualTo("test_rock");
        assertThat(place.terrain()).isEqualTo("Rock");
        assertThat(facts(place))
                .containsExactlyElementsOf(facts(only(load(ROCK))).toList());
        assertThat(place.realmPlayersMayEnter()).contains(playersMayEnter);
        assertThat(place.realmPortal()).contains(portal);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "[]|realm must be a { } block",
                "null|realm must be a { } block",
                "{\"playersMayEnter\": \"true\"}|realm.playersMayEnter must be true or false",
                "{\"seeing\": \"both\"}|realm.seeing is only for layers",
                "{\"chat\": \"both\"}|realm.chat is only for layers",
                "{\"voice\": \"both\"}|realm.voice is only for layers",
                "{\"hitting\": \"both\"}|realm.hitting is only for layers",
                "{\"weather\": \"both\"}|realm.weather is only for layers",
                "{\"useBlocks\": false}|realm.useBlocks is only for layers",
                "{\"stayOnDeath\": false}|realm.stayOnDeath is only for layers",
                "{\"watchers\": []}|realm.watchers is only for layers",
                "{\"portal\": \"true\"}|realm.portal must be true or false",
                "{\"death\": true}|realm.death must be a { } block",
                "{\"death\": {\"atMost\": -50}}|realm.death.atMost or realm.death.atLeast needs a standing",
                "{\"death\": {\"standing\": \"test:karma\"}}|realm.death.standing needs atMost or atLeast",
                "{\"death\": {\"standing\": \"test:karma\", \"atMost\": -50, \"atLeast\": -40}}|realm.death.standing must have atMost or atLeast, not both",
                "{\"death\": {\"standing\": \"\", \"atMost\": -50}}|realm.death.standing needs a text",
                "{\"death\": {\"standing\": \"Test:Karma\", \"atMost\": -50}}|realm.death.standing must look like mod:name, in small letters",
                "{\"death\": {\"standing\": \"test:karma\", \"atMost\": \"x\"}}|realm.death.atMost needs a number"
            })
    void ownLandRefusesInvalidRealmFields(String rules, String reason) {
        PlaceCatalog loaded = load(ownLand(ROCK, rules));

        assertThat(loaded.places()).isEmpty();
        assertThat(loaded.sky()).isEmpty();
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactly("this place is off: " + reason);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{\"death\": {\"standing\": \"test:karma\", \"atMost\": -50}}|-50|",
                "{\"death\": {\"standing\": \"test:karma\", \"atLeast\": 50}}||50",
                "{\"death\": {\"standing\": \"test:karma\", \"atMost\": 0}}|0|",
                "{\"death\": {\"standing\": \"test:karma\", \"atLeast\": 0}}||0",
                "{\"death\": {\"standing\": \"test:karma\", \"atMost\": 1.7976931348623157E308}}|1.7976931348623157E308|",
                "{\"death\": {\"standing\": \"test:karma\", \"atLeast\": -1.7976931348623157E308}}||-1.7976931348623157E308"
            })
    void ownLandAcceptsValidDeathStandings(String rules, String atMost, String atLeast) {
        PlaceCatalog loaded = load(ownLand(ROCK, rules));

        assertThat(loaded.problems()).isEmpty();
        assertThat(loaded.places()).hasSize(1);
        PlaceSheet place = only(loaded);
        assertThat(place.realmDeathStanding()).contains("test:karma");
        if (atMost == null || atMost.isBlank()) {
            assertThat(place.realmDeathAtMost()).isEmpty();
        } else {
            assertThat(place.realmDeathAtMost()).contains(Double.parseDouble(atMost));
        }
        if (atLeast == null || atLeast.isBlank()) {
            assertThat(place.realmDeathAtLeast()).isEmpty();
        } else {
            assertThat(place.realmDeathAtLeast()).contains(Double.parseDouble(atLeast));
        }
    }

    @Test
    void aHiddenLayerCannotTakeDeaths() {
        PlaceCatalog loaded = load(ROCK, veil("test:rock", "{\"death\": {}}"));

        assertThat(loaded.realms()).isEmpty();
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .singleElement()
                .asString()
                .contains("realm.death is only for realms with their own land");
    }

    @Test
    void ownLandStopsItsOrbitAndSkyReferencesButHoldsLayers() {
        PlaceCatalog loaded = new PlaceFiles(
                        Map.of(
                                "land.json", ownLand(orbiting("test:rock", "test:sun"), "{}"),
                                "sun.json", SUN,
                                "layer.json", veil("test:rock", "{}"),
                                "child.json", naming(SUN.replace("test:sun", "test:moth"), "test:rock"),
                                "orbiter.json", orbiting("test:gnat", "test:rock")),
                        folder,
                        log)
                .load();

        assertThat(loaded.places()).extracting(PlaceSheet::id).contains("test:rock");
        assertThat(loaded.sky()).extracting(SkyBody::id).doesNotContain("test:rock", "test:veil");
        assertThat(body(loaded, "test:moth").declaredIn()).isEmpty();
        assertThat(body(loaded, "test:gnat").orbit()).isEmpty();
        assertThat(loaded.realms())
                .extracting(Realm::id, Realm::world)
                .containsExactly(tuple("test:veil", "test:rock"));
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactlyInAnyOrder(
                        "its orbit is ignored: orbit does not belong in a realm with its own land",
                        "its \"in\" is ignored: in names test:rock, which is a realm and no body",
                        "its orbit is ignored: orbit.around names test:rock, which is a realm and no body");
    }

    @Test
    void aLayerCannotShareTheIdOfARealmWithOwnLand() {
        PlaceCatalog loaded = load(ownLand(ROCK, "{}"), veil("test:rock", "{}").replace("test:veil", "test:rock"));

        assertThat(only(loaded).id()).isEqualTo("test:rock");
        assertThat(loaded.realms()).isEmpty();
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .containsExactly("its \"realm\" is ignored: test:rock is already a place");
    }

    @Test
    void anAdminCanAddAndRemoveRealmRulesOnAnOrbitlessPlace() throws IOException {
        admin("rock.json", "{ \"realm\": { \"playersMayEnter\": true } }");
        assertThat(only(load(ROCK)).realmPlayersMayEnter()).contains(true);
        assertThat(load(ROCK).sky()).isEmpty();

        Files.delete(folder.resolve("rock.json"));
        assertThat(body(load(ROCK), "test:rock").id()).isEqualTo("test:rock");

        admin("rock.json", "{ \"realm\": null }");
        PlaceCatalog loaded = load(ownLand(ROCK, "{}"));
        assertThat(loaded.problems()).isEmpty();
        assertThat(loaded.sky()).extracting(SkyBody::id).containsExactly("test:rock");
        assertThat(only(loaded).realmPlayersMayEnter()).isEmpty();
    }

    @Test
    void anAdminOverrideCannotTurnAnOrbitingShippedPlanetIntoARealm() throws IOException {
        admin("mars.json", "{ \"realm\": {} }");
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::file, PlaceCatalog.Problem::reason)
                .contains(tuple(
                        "mars.json",
                        "the server's own file is ignored: orbit does not belong in a realm with its own land"));
        assertThat(body(loaded, "multiversaltale:mars").orbit()).isPresent();
    }

    @Test
    void aRealmMustBeInAWorld() {
        for (String in : List.of("test:sun", "test:nowhere")) {
            PlaceCatalog loaded = load(ROCK, SUN, veil(in, "{}"));

            assertThat(loaded.realms()).as(in).isEmpty();
            assertThat(loaded.problems())
                    .as(in)
                    .extracting(PlaceCatalog.Problem::reason)
                    .anyMatch(reason -> reason.contains("its \"realm\" is ignored"));
        }
        assertThat(load(ROCK, veil("test:rock", "{}").replace("\"in\": \"test:rock\", ", ""))
                        .realms())
                .isEmpty();
        assertThat(load(ROCK, veil("multiversaltale:earth", "{}")).realms()).hasSize(1);
    }

    @Test
    void aBodyThatIsNoPlaceIsOnlyInTheSky() {
        PlaceCatalog loaded = load(ROCK, SUN);

        assertThat(loaded.problems()).isEmpty();
        assertThat(loaded.places()).extracting(PlaceSheet::id).containsExactly("test:rock");
        assertThat(loaded.sky()).extracting(SkyBody::id).containsExactly("test:rock", "test:sun");
    }

    @Test
    void aBodyThatIsNoPlaceHasNoWorld() {
        PlaceCatalog loaded = load(
                ROCK,
                SUN.replace(
                        "\"place\": false", "\"place\": false, \"world\": { \"terrain\": \"A\", \"weather\": \"B\" }"));

        assertThat(loaded.sky()).extracting(SkyBody::id).containsExactly("test:rock");
        assertThat(loaded.problems())
                .singleElement()
                .satisfies(problem -> assertThat(problem.reason()).contains("world"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            "test:sun"
            {}
            { "around": "sun" }
            { "around": "test:nobody" }
            { "around": "test:rock" }
            { "around": "test:sun", "distance": { "value": 0, "unit": "km", "source": "book" } }
            { "around": "test:sun", "distance": { "value": 5, "unit": "m", "source": "book" } }
            { "around": "test:sun", "distance": { "value": 5, "unit": "km" } }
            { "around": "test:sun", "facesParent": "yes" }
            { "around": "test:sun", "period": { "value": 0, "unit": "earth days", "source": "book" } }
            """)
    void aBrokenOrbitLosesTheOrbitAndNotThePlace(String orbit) {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.add("orbit", JsonParser.parseString(orbit));

        PlaceCatalog loaded = load(sheet.toString(), SUN);

        assertThat(loaded.places()).extracting(PlaceSheet::id).containsExactly("test:rock");
        assertThat(body(loaded, "test:rock").orbit()).isEmpty();
        assertThat(loaded.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.file()).isEqualTo("rock.json");
            assertThat(problem.reason()).contains("orbit");
        });
    }

    @Test
    void twoBodiesThatCircleEachOtherBothLoseTheirOrbit() {
        PlaceCatalog loaded = load(orbiting("test:rock", "test:sun"), SUN.replace("\"place\"", """
                "orbit": { "around": "test:rock" }, "place\""""));

        assertThat(loaded.sky())
                .hasSize(2)
                .allSatisfy(body -> assertThat(body.orbit()).isEmpty());
        assertThat(loaded.problems())
                .hasSize(2)
                .allSatisfy(problem -> assertThat(problem.reason()).contains("circle"));
    }

    @Test
    void whatASheetIsInIsItsParentAndAnOrbitIsOneToo() {
        PlaceCatalog named = load(naming(ROCK, "test:sun"), SUN);
        assertThat(body(named, "test:rock").parent()).contains("test:sun");
        assertThat(named.problems()).isEmpty();

        PlaceCatalog circling = load(orbiting("test:rock", "test:sun"), SUN);
        assertThat(body(circling, "test:rock").parent()).contains("test:sun");
        assertThat(body(circling, "test:sun").parent()).isEmpty();
    }

    @Test
    void aParentThatIsNotThereIsDroppedAndTold() {
        PlaceCatalog loaded = load(naming(ROCK, "test:nowhere"), SUN);

        assertThat(loaded.places()).extracting(PlaceSheet::id).containsExactly("test:rock");
        assertThat(body(loaded, "test:rock").parent()).isEmpty();
        assertThat(loaded.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.file()).isEqualTo("rock.json");
            assertThat(problem.reason()).contains("in names test:nowhere");
        });
    }

    @Test
    void parentsThatGoInACircleAreCut() {
        PlaceCatalog loaded = load(naming(ROCK, "test:sun"), naming(SUN, "test:rock"));

        assertThat(loaded.sky())
                .hasSize(2)
                .allSatisfy(body -> assertThat(body.parent()).isEmpty());
        assertThat(loaded.problems())
                .hasSize(2)
                .allSatisfy(problem -> assertThat(problem.reason()).contains("circle"));
    }

    @Test
    void aCircleThroughAnOrbitIsCutAtTheNamedParent() {
        PlaceCatalog loaded = load(orbiting("test:rock", "test:sun"), naming(SUN, "test:rock"));

        assertThat(body(loaded, "test:sun").parent()).isEmpty();
        assertThat(body(loaded, "test:rock").parent()).contains("test:sun");
        assertThat(loaded.problems())
                .singleElement()
                .satisfies(problem -> assertThat(problem.file()).isEqualTo("sun.json"));
    }

    private static String naming(String text, String parent) {
        JsonObject sheet = JsonParser.parseString(text).getAsJsonObject();
        sheet.addProperty("in", parent);
        return sheet.toString();
    }

    @Test
    void anOrbitNamesTheParentAndNothingElseIsNeeded() {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.add("orbit", JsonParser.parseString("{ \"around\": \"test:sun\" }"));

        Orbit orbit = body(load(sheet.toString(), SUN), "test:rock").orbit().orElseThrow();

        assertThat(orbit.facesParent()).isFalse();
        assertThat(orbit.distance()).isInstanceOf(Fact.Unknown.class);
    }

    @Test
    void anAdminsFileStillCountsWhenOurOrbitIsBroken() throws IOException {
        admin("rock.json", """
                { "seasons": "test:other" }
                """);
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.addProperty("orbit", "test:sun");

        PlaceCatalog loaded = load(sheet.toString(), SUN);

        assertThat(body(loaded, "test:rock").seasons()).contains("test:other");
        assertThat(loaded.problems()).hasSize(1);
    }

    @Test
    void anAdminsWrongOrbitLeavesTheOriginal() throws IOException {
        admin("rock.json", """
                { "orbit": { "around": 5 } }
                """);

        PlaceCatalog loaded = load(orbiting("test:rock", "test:sun"), SUN);

        assertThat(body(loaded, "test:rock").orbit()).isPresent();
        assertThat(loaded.problems()).hasSize(1);
    }

    @Test
    void anAdminsOrbitKeepsTheSourceOnlyOfUnchangedNumbers() throws IOException {
        admin("rock.json", """
                { "orbit": { "around": "test:sun",
                    "distance": { "value": 2000, "unit": "km", "source": "book" },
                    "tilt": { "value": 3, "unit": "degrees" } } }
                """);

        Orbit orbit = body(load(orbiting("test:rock", "test:sun"), SUN), "test:rock")
                .orbit()
                .orElseThrow();

        assertThat(known(orbit.distance())).isEqualTo(new Fact.Known<>(2000.0, "", Optional.empty()));
        assertThat(known(orbit.tilt()).value()).isEqualTo(3);
    }

    @Test
    void anOrbitThatOnlyTheAdminGivesDoesNotBorrowOurSource() throws IOException {
        admin("rock.json", """
                { "orbit": { "around": "test:sun",
                    "distance": { "value": 2000, "unit": "km", "source": "book" } } }
                """);

        Orbit orbit = body(load(ROCK, SUN), "test:rock").orbit().orElseThrow();

        assertThat(known(orbit.distance())).isEqualTo(new Fact.Known<>(2000.0, "", Optional.empty()));
    }

    private static final String WORLD = """
            {"id": "test:rock", "name": "Rock", "world": {"terrain": "Stone", "weather": "Clear"},
             "temperatureMin": {"value": 95, "unit": "K", "source": "book"},
             "temperatureMax": {"value": 390, "unit": "K", "source": "book"},
             "x:mine": 1,
             "sources": {"book": {"url": "https://example.org/book", "checked": "2026-12-25"}}}""";

    private static String universe(String entry) {
        return "{\"id\": \"test:else\", \"name\": \"Else\", \"place\": false, \"universe\": true, "
                + "\"counterparts\": [" + entry + "]}";
    }

    private static final String TWIN = "{\"of\": \"test:rock\", \"id\": \"test:twin\", \"name\": \"Twin\", "
            + "\"in\": \"test:else\", \"eternal\": \"night\", \"world\": {\"weather\": \"Dark\"}}";

    private PlaceFiles universeFiles(String world, String universe) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("rock.json", world);
        files.put("else.json", universe);
        return new PlaceFiles(files, folder, log);
    }

    @Test
    void aCounterpartCopiesItsSourceAndSaysOnlyWhatDiffers() {
        PlaceCatalog loaded = universeFiles(WORLD, universe(TWIN)).load();

        PlaceSheet rock = shipped(loaded, "test:rock");
        PlaceSheet twin = shipped(loaded, "test:twin");
        assertThat(twin.name()).isEqualTo("Twin");
        assertThat(twin.terrain()).isEqualTo(rock.terrain());
        assertThat(twin.weather()).isEqualTo("Dark");
        assertThat(twin.temperatureMin()).isEqualTo(rock.temperatureMin());
        assertThat(twin.fixedSky()).isNotEqualTo(rock.fixedSky());
        assertThat(body(loaded, "test:twin").extras()).isEmpty();
        assertThat(loaded.universeOf())
                .containsOnly(Map.entry("test:else", "test:else"), Map.entry("test:twin", "test:else"));
        assertThat(loaded.sourceOf()).containsOnly(Map.entry("test:twin", "test:rock"));
        assertThat(loaded.problems()).extracting(PlaceCatalog.Problem::file).containsExactly("rock.json");
    }

    @Test
    void aWrongCounterpartIsOffAndSaysWhy() {
        Map.of(
                        TWIN.replace("test:rock", "test:none"),
                        "no world sheet",
                        TWIN.replace("test:twin", "test:rock"),
                        "already",
                        TWIN.replace("\"in\": \"test:else\"", "\"in\": \"test:rock\""),
                        "in must lead up to",
                        TWIN.replace("\"eternal\"", "\"gravity\""),
                        "gravity cannot be set",
                        TWIN.replace("\"weather\": \"Dark\"", "\"sky\": \"Dark\""),
                        "world.sky cannot be set",
                        TWIN + ", "
                                + TWIN.replace("test:rock", "test:twin")
                                        .replace("test:twin\", \"name", "test:third\", \"name"),
                        "itself a counterpart")
                .forEach((entry, why) -> {
                    PlaceCatalog loaded = universeFiles(WORLD, universe(entry)).load();

                    assertThat(loaded.problems())
                            .extracting(PlaceCatalog.Problem::reason)
                            .anyMatch(reason -> reason.contains(why));
                });
    }

    @Test
    void aCounterpartWhoseWorldWasMadeKeepsItsSheetUntilTheCopyIsDeleted() throws IOException {
        PlaceFiles first = universeFiles(WORLD, universe(TWIN));
        first.load();
        first.freeze("test:twin");
        first.freeze("test:rock");
        String changed = WORLD.replace("95", "96").replace("Stone", "Sand");

        PlaceSheet kept = shipped(universeFiles(changed, universe(TWIN)).load(), "test:twin");
        assertThat(kept.terrain()).isEqualTo("Stone");
        assertThat(known(kept.temperatureMin()).value()).isEqualTo(95.0);
        // The source may even be gone.
        PlaceSheet alone = shipped(
                universeFiles(changed.replace("test:rock", "test:moved"), universe(TWIN))
                        .load(),
                "test:twin");
        assertThat(alone.terrain()).isEqualTo("Stone");

        Files.delete(folder.resolve("frozen").resolve("test.twin.json"));
        assertThat(shipped(universeFiles(changed, universe(TWIN)).load(), "test:twin")
                        .terrain())
                .isEqualTo("Sand");
        assertThat(folder.resolve("frozen")).isEmptyDirectory();
    }

    @Test
    void aValueTheAdminChangedOnTheSourceIsCopiedToo() throws IOException {
        Files.writeString(folder.resolve("rock.json"), "{\"temperatureMin\": {\"value\": 80, \"unit\": \"K\"}}");
        PlaceFiles files = universeFiles(WORLD, universe(TWIN));

        assertThat(known(shipped(files.load(), "test:twin").temperatureMin()).value())
                .isEqualTo(80.0);
        files.freeze("test:twin");
        assertThat(known(shipped(universeFiles(WORLD, universe(TWIN)).load(), "test:twin")
                                .temperatureMin())
                        .value())
                .isEqualTo(80.0);
    }

    @Test
    void claimingTheWorldOfACounterpartSavesItsSheet() {
        var places = net.ofatech.multiversaltale.application.place.Places.withoutOwners(
                universeFiles(WORLD, universe(TWIN)));
        places.setOtherUniverses(true);

        places.claimWorld(places.get("test:twin").orElseThrow());

        assertThat(folder.resolve("frozen").resolve("test.twin.json")).exists();
    }

    @Test
    void theShippedSkyGivesTheLimitsInTheDesign() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        SkyBody sun = body(loaded, "multiversaltale:sun");
        SkyBody earth = body(loaded, "multiversaltale:earth");
        SkyBody moon = body(loaded, "multiversaltale:moon");
        EclipseLimits limits = EclipseLimits.of(sun, earth, moon).orElseThrow();
        assertThat(limits.solar()).isCloseTo(1.474, within(0.0005));
        assertThat(limits.lunar()).isCloseTo(0.946, within(0.0005));
        assertThat(limits.total()).isCloseTo(0.428, within(0.0005));
        assertThat(limits.tilt()).isEqualTo(5.145);
        assertThat(earth.orbit().orElseThrow().around()).isEqualTo(sun.id());
        assertThat(moon.orbit().orElseThrow().around()).isEqualTo(earth.id());
        assertThat(moon.orbit().orElseThrow().facesParent()).isTrue();
        assertThat(known(earth.axisTilt()).value()).isEqualTo(23.44);
        assertThat(moon.axisTilt()).isInstanceOf(Fact.Unknown.class);
        assertThat(loaded.places())
                .extracting(PlaceSheet::id)
                .containsExactlyInAnyOrder(
                        "multiversaltale:moon",
                        "multiversaltale:mars",
                        "multiversaltale:other_mars",
                        "multiversaltale:mercury",
                        "multiversaltale:io",
                        "multiversaltale:europa",
                        "multiversaltale:callisto",
                        "multiversaltale:titan",
                        "multiversaltale:open_space",
                        "multiversaltale:quiet_hollow");
    }

    @Test
    void theShippedEarthSaysWhatTheMainWorldIsByTheGamesOwnRules() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        PlaceSheet main = loaded.main().orElseThrow();
        assertThat(main.id()).isEqualTo("multiversaltale:earth");
        assertThat(rule(main.gravity())).isEqualTo(9.81);
        assertThat(rule(main.pressure())).isEqualTo(101_325.0);
        assertThat(rule(main.air())).containsOnly(Map.entry("O2", 0.21), Map.entry("N2", 0.78));
        assertThat(rule(main.airDensity())).isEqualTo(1.2);
        assertThat(rule(main.dayLength())).isEqualTo(1.0);
        for (Fact<Double> none :
                List.of(main.temperatureMin(), main.temperatureMax(), main.sunlight(), main.radiation())) {
            assertThat(none).isEqualTo(new Fact.Unknown<Double>("Hytale has no such thing"));
        }
        assertThat(loaded.places()).extracting(PlaceSheet::id).doesNotContain(main.id());
        assertThat(loaded.problems()).isEmpty();
    }

    @Test
    void anAdminsValueForTheMainWorldIsTold() throws IOException {
        admin("earth.json", "{ \"gravity\": { \"value\": 5, \"unit\": \"m/s2\", \"rule\": \"ours\" } }");

        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(rule(loaded.main().orElseThrow().gravity())).isEqualTo(5.0);
        assertThat(loaded.problems()).isEmpty();
    }

    @Test
    void anAdminsCopyOfTheEarlierEarthStillLoads() throws IOException {
        admin("earth.json", """
                {
                  "id": "multiversaltale:earth",
                  "name": "multiversaltale.places.earth.name",
                  "place": false,
                  "radius": { "value": 6378.1, "unit": "km", "source": "nssdc-earth", "note": "equator" },
                  "axisTilt": { "value": 23.44, "unit": "degrees", "source": "nssdc-earth" },
                  "orbit": {
                    "around": "multiversaltale:sun",
                    "distance": { "value": 149598000, "unit": "km", "source": "nssdc-earth", "note": "half the length of the orbit" },
                    "period": { "value": 365.256, "unit": "earth days", "source": "nssdc-earth" }
                  },
                  "sources": {
                    "nssdc-earth": { "url": "https://nssdc.gsfc.nasa.gov/planetary/factsheet/earthfact.html", "checked": "2026-12-24" }
                  }
                }
                """);

        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(rule(loaded.main().orElseThrow().gravity())).isEqualTo(9.81);
        assertThat(loaded.problems()).isEmpty();
    }

    @Test
    void theFiveNewWorldsShipWithTheirValuesAndGround() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.problems()).isEmpty();
        // Ground, sky, pressure Pa, gravity m/s2, sunlight W/m2, day length in Earth days.
        Map<String, List<Object>> expected = new LinkedHashMap<>();
        expected.put("titan", List.of("MT_Titan", "MT_Titan_Sky", 162000.0, 1.35, 14.82, 15.945448));
        expected.put("europa", List.of("MT_Ice", "MT_Open_Space_Sky", 0.0, 1.31, 50.26, 3.525463));
        expected.put("callisto", List.of("MT_Ice", "MT_Open_Space_Sky", 0.0, 1.24, 50.26, 16.69044));
        expected.put("mercury", List.of("MT_Moon", "MT_Open_Space_Sky", 5.0e-10, 3.7, 9082.7, 175.94));
        expected.put("io", List.of("MT_Io", "MT_Open_Space_Sky", 0.0, 1.8, 50.26, 1.762732));
        expected.forEach((name, values) -> {
            PlaceSheet place = shipped(loaded, "multiversaltale:" + name);
            assertThat(List.<Object>of(
                            place.terrain(),
                            place.weather(),
                            known(place.pressure()).value(),
                            known(place.gravity()).value(),
                            known(place.sunlight()).value(),
                            known(place.dayLength()).value()))
                    .as(name)
                    .isEqualTo(values);
        });
        assertThat(shipped(loaded, "multiversaltale:callisto").radiation()).isInstanceOf(Fact.Unknown.class);
        assertThat(shipped(loaded, "multiversaltale:europa").radiation()).isInstanceOf(Fact.Unknown.class);
        assertThat(shipped(loaded, "multiversaltale:io").radiation()).isInstanceOf(Fact.Unknown.class);
    }

    @Test
    void theRestOfTheSolarSystemShipsAsFactsOnly() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.problems()).isEmpty();
        // Gravity m/s2, pressure Pa, coldest K, hottest K; -1 is unknown. NASA and JPL, see the sheets.
        Map<String, List<Double>> expected = new LinkedHashMap<>();
        expected.put("sun", List.of(274.0, -1.0, 5772.0, 5772.0));
        expected.put("venus", List.of(8.87, 9200000.0, 737.0, 737.0));
        expected.put("jupiter", List.of(25.92, -1.0, 165.0, 165.0));
        expected.put("saturn", List.of(11.19, -1.0, 134.0, 134.0));
        expected.put("uranus", List.of(9.01, -1.0, 76.0, 76.0));
        expected.put("neptune", List.of(11.27, -1.0, 72.0, 72.0));
        expected.put("pluto", List.of(0.62, 1.3, 24.0, 38.0));
        expected.put("ganymede", List.of(1.43, -1.0, 90.0, 160.0));
        expected.put("enceladus", List.of(0.11, -1.0, 72.0, 72.0));
        expected.put("titania", List.of(0.36, -1.0, -1.0, -1.0));
        expected.put("triton", List.of(0.78, -1.0, 38.0, 38.0));
        expected.put("ceres", List.of(0.28, -1.0, -1.0, -1.0));
        expected.forEach((name, values) -> {
            var body = loaded.sky().stream()
                    .filter(each -> each.id().equals("multiversaltale:" + name))
                    .findFirst()
                    .orElseThrow();
            var surface = body.surface();
            assertThat(Stream.of(surface.gravity(), surface.pressure(), surface.coldest(), surface.hottest())
                            .map(fact -> fact instanceof Fact.Known<Double> known ? known.value() : -1.0)
                            .toList())
                    .as(name)
                    .isEqualTo(values);
            assertThat(loaded.places()).noneMatch(place -> place.id().equals(body.id()));
        });
    }

    @Test
    void onlyTheEarthMayGiveValuesWithoutBeingAPlace() throws IOException {
        admin("sun.json", "{ \"sunlight\": { \"value\": 1, \"unit\": \"W/m2\", \"rule\": \"ours\" } }");

        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();

        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .anyMatch(reason -> reason.contains("sunlight does not belong"));
    }

    @Test
    void anotherBodyThatIsNoPlaceIsNotTakenForTheMainWorld() {
        assertThat(new PlaceFiles(Map.of("sun.json", SUN), folder, log).load().main())
                .isEmpty();
    }

    @Test
    void aSheetSaysWhatWeatherItsPlaceHas() throws IOException {
        admin("rock.json", """
                { "pressure": { "value": 600, "unit": "Pa", "rule": "ours" },
                  "planetWeather": [
                    { "kind": "multiversaltale:storm", "everyDays": 20, "minutes": 60, "weather": "Sand" },
                    { "kind": "multiversaltale:aurora", "everyDays": 5, "strength": 2 } ] }
                """);

        PlaceCatalog loaded = load(ROCK);

        assertThat(loaded.places().get(0).planetWeather())
                .containsExactly(
                        new PlanetWeather(PlanetWeather.STORM, 20, 60, 1, Optional.of("Sand")),
                        new PlanetWeather(PlanetWeather.AURORA, 5, 0, 2, Optional.empty()));
        assertThat(loaded.problems()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{ 'kind': 'multiversaltale:storm', 'everyDays': 0 }|everyDays",
                "{ 'kind': 'multiversaltale:storm', 'everyDays': 1001 }|everyDays",
                "{ 'kind': 'multiversaltale:storm' }|everyDays",
                "{ 'kind': 'multiversaltale:storm', 'everyDays': 2, 'strength': 4 }|strength",
                "{ 'kind': 'multiversaltale:storm', 'everyDays': 2, 'minutes': 20000 }|minutes",
                "{ 'kind': 'storm', 'everyDays': 2 }|kind",
                "{ 'kind': 'a:b', 'everyDays': 2 }, { 'kind': 'a:b', 'everyDays': 3 }|twice",
            })
    void aWrongWeatherEntryIsRefused(String entry, String says) throws IOException {
        admin("rock.json", "{ \"planetWeather\": [ " + entry.replace('\'', '"') + " ] }");

        PlaceCatalog loaded = load(ROCK);

        assertThat(loaded.places().get(0).planetWeather()).isEmpty();
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .anyMatch(reason -> reason.contains(says));
    }

    @ParameterizedTest
    @CsvSource({
        "multiversaltale:storm, 99, needs air",
        "multiversaltale:sandstorm, 600, there is no weather kind",
    })
    void weatherThatCannotBeThereIsKeptAndReported(String kind, int pascal, String says) throws IOException {
        admin("rock.json", """
                { "pressure": { "value": %d, "unit": "Pa", "rule": "ours" },
                  "planetWeather": [ { "kind": "%s", "everyDays": 2 } ] }
                """.formatted(pascal, kind));

        PlaceCatalog loaded = load(ROCK);

        assertThat(loaded.places().get(0).planetWeather()).hasSize(1);
        assertThat(loaded.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .anyMatch(reason -> reason.contains(says));
    }

    @Test
    void unknownPressureIsNoAirForWeather() throws IOException {
        admin("rock.json", "{ \"planetWeather\": [ { \"kind\": \"multiversaltale:aurora\", \"everyDays\": 2 } ] }");

        assertThat(load(ROCK).problems())
                .extracting(PlaceCatalog.Problem::reason)
                .anyMatch(reason -> reason.contains("needs air"));
    }

    private static <T> T rule(Fact<T> fact) {
        Fact.Known<T> known = (Fact.Known<T>) fact;
        assertThat(known.gameRule()).as("a game rule").isTrue();
        return known.value();
    }

    @Test
    void anUnknownSizeGivesNoLimits() {
        PlaceCatalog loaded = new PlaceFiles(PlaceFiles.shipped(), folder, log).load();
        SkyBody sun = body(loaded, "multiversaltale:sun");
        SkyBody earth = body(loaded, "multiversaltale:earth");
        SkyBody moon = body(loaded, "multiversaltale:moon");
        SkyBody unmeasured =
                new SkyBody(sun.id(), sun.name(), new Fact.Unknown<>("?"), sun.axisTilt(), sun.orbit(), sun.seasons());

        assertThat(EclipseLimits.of(unmeasured, earth, moon)).isEmpty();
        assertThat(EclipseLimits.of(sun, earth.withoutOrbit(), moon)).isEmpty();
        assertThat(EclipseLimits.of(sun, earth, moon.withoutOrbit())).isEmpty();
    }

    private static final String SUN = """
            { "id": "test:sun", "name": "places.sun.name", "place": false, "radius": { "unknown": "Nobody measured it" } }
            """;

    private static String orbiting(String id, String around) {
        JsonObject sheet = JsonParser.parseString(ROCK).getAsJsonObject();
        sheet.addProperty("id", id);
        sheet.addProperty("seasons", "test:two_seasons");
        sheet.add("axisTilt", JsonParser.parseString("""
                { "value": 12, "unit": "degrees", "source": "book" }
                """));
        sheet.add("orbit", JsonParser.parseString("""
                { "around": "%s", "facesParent": true,
                  "distance": { "value": 1000, "unit": "km", "source": "book" },
                  "period": { "unknown": "Nobody measured it" } }
                """.formatted(around)));
        return sheet.toString();
    }

    private static SkyBody body(PlaceCatalog loaded, String id) {
        return loaded.sky().stream()
                .filter(body -> body.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void aStarsStrengthThatIsNoStrengthIsRefused() {
        for (String watts : List.of("-1", "0", "NaN", "\"NaN\"", "Infinity", "1e999")) {
            log.lines.clear();
            PlaceCatalog loaded = load(ROCK.replaceFirst(
                    "\\{", "{ \"luminosity\": { \"value\": " + watts + ", \"unit\": \"W\", \"source\": \"book\" },"));

            assertThat(loaded.sky()).as(watts).isEmpty();
            assertThat(log.lines).as(watts).anyMatch(line -> line.contains("rock.json") && line.contains("luminosity"));
        }
    }

    private PlaceCatalog load(String rock, String sun) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("rock.json", rock);
        files.put("sun.json", sun);
        return new PlaceFiles(files, folder, log).load();
    }

    private static PlaceSheet shipped(PlaceCatalog loaded, String id) {
        return loaded.places().stream()
                .filter(place -> place.id().equals(id))
                .findFirst()
                .orElseThrow();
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

    private PlaceCatalog load(String rock, String sun, String veil) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("rock.json", rock);
        files.put("sun.json", sun);
        files.put("veil.json", veil);
        return new PlaceFiles(files, folder, log).load();
    }

    private PlaceCatalog load(String rock, String veil, String moth, String gnat) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("rock.json", rock);
        files.put("veil.json", veil);
        files.put("moth.json", moth);
        files.put("gnat.json", gnat);
        return new PlaceFiles(files, folder, log).load();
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

    @Test
    void everyShippedPlaceHasAName() {
        assertThat(new PlaceFiles(PlaceFiles.shipped(), folder, log).load().places())
                .isNotEmpty()
                .allSatisfy(place -> assertThat(Lang.read("en-US")).containsKey(place.name()));
    }
}
