package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.Season;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JsonSkyFilesTest {

    private static final SkyEvent ORIGINAL = new SkyEvent(
            "test:moon",
            "Moon",
            SkyMoment.FULL_MOON,
            0.5,
            Set.of(SkyEvent.MAIN_WORLD),
            30,
            Optional.of("Red_Sky"),
            5,
            true);

    @Test
    void anEntryCanBeSwitchedOff() throws IOException {
        event("moon.json", "{ \"id\": \"test:moon\", \"enabled\": false }");
        write("seasons", "two.json", "{ \"id\": \"test:two\", \"enabled\": false }");
        SeasonSet two = new SeasonSet("test:two", List.of(new Season("wet", "Wet", 1, 2)));

        assertThat(changed(ORIGINAL)).isNull();
        assertThat(files().seasons().getFirst().change().apply(Optional.of(two)))
                .isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\""})
    void aFileCanTakeTheWeatherAway(String weather) throws IOException {
        event("moon.json", "{ \"id\": \"test:moon\", \"weather\": " + weather + " }");

        assertThat(changed(ORIGINAL).weather()).isEmpty();
    }

    @Test
    void aFileCannotTakeTheWeatherFromAnEntryWithAKind() throws IOException {
        SkyEvent storm = SkyEvent.builder("test:moon", "Moon", SkyMoment.FULL_MOON)
                .kind(PlanetWeather.STORM)
                .weather("Red_Sky")
                .build();
        event("moon.json", "{ \"id\": \"test:moon\", \"weather\": null }");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> changed(storm))
                .withMessage("an event with a kind needs a weather");
    }

    @Test
    void everyFileThatIsNotReadIsNamed() throws IOException {
        event("good.json", "{ \"id\": \"test:a\" }");
        event("broken.json", "{");
        event("caps.JSON", "{}");
        write("seasons", "two.json.txt", "{}");
        write("seasons", "notes.txt", "a note of the admin");

        assertThat(files().problems())
                .extracting(PlaceCatalog.Problem::file)
                .containsExactlyInAnyOrder("sky_events/broken.json", "sky_events/caps.JSON", "seasons/two.json.txt");
    }

    @TempDir
    Path folder;

    private final RecordingLog log = new RecordingLog();

    @Test
    void withoutFoldersThereIsNothingToChange() {
        assertThat(files().events()).isEmpty();
        assertThat(files().seasons()).isEmpty();
        assertThat(log.lines).isEmpty();
    }

    @Test
    void aNewEventTakesTheUsualValuesForWhatItLeavesOut() throws IOException {
        event("new.json", """
                { "id": "test:stars", "name": "Falling stars", "when": "night" }
                """);

        EntryChange<SkyEvent> change = files().events().getFirst();

        assertThat(change.file()).isEqualTo("new.json");
        assertThat(change.id()).isEqualTo("test:stars");
        assertThat(change.change().apply(Optional.empty()))
                .isEqualTo(new SkyEvent(
                        "test:stars",
                        "Falling stars",
                        SkyMoment.NIGHT,
                        1,
                        Set.of(SkyEvent.MAIN_WORLD),
                        0,
                        Optional.empty(),
                        0,
                        true));
    }

    @Test
    void everyFieldOfAnEventIsRead() throws IOException {
        event("moon.json", """
                { "id": "test:moon", "name": "Other", "when": "lunar_eclipse", "chance": 0.25,
                  "places": ["test:rock", "test:ice"], "minutes": 90, "weather": "Blue_Sky", "rank": -3, "warn": false }
                """);

        assertThat(changed(ORIGINAL))
                .isEqualTo(new SkyEvent(
                        "test:moon",
                        "Other",
                        SkyMoment.LUNAR_ECLIPSE,
                        0.25,
                        Set.of("test:rock", "test:ice"),
                        90,
                        Optional.of("Blue_Sky"),
                        -3,
                        false));
    }

    @Test
    void aKnownEventKeepsWhatTheFileDoesNotName() throws IOException {
        event("moon.json", """
                { "id": "test:moon", "chance": 0.1 }
                """);

        assertThat(changed(ORIGINAL))
                .isEqualTo(new SkyEvent(
                        "test:moon",
                        "Moon",
                        SkyMoment.FULL_MOON,
                        0.1,
                        Set.of(SkyEvent.MAIN_WORLD),
                        30,
                        Optional.of("Red_Sky"),
                        5,
                        true));
    }

    @Test
    void theRulesForNightsAreReadAndKept() throws IOException {
        event("a.json", """
                { "id": "test:stars", "name": "Stars", "when": "night", "atLeast": 7,
                  "moon": ["full", "new"], "seasons": ["spring"] }
                """);

        SkyEvent read = files().events().getFirst().change().apply(Optional.empty());

        assertThat(read.atLeast()).isEqualTo(7);
        assertThat(read.moon()).containsExactlyInAnyOrder(MoonPhase.FULL, MoonPhase.NEW);
        assertThat(read.seasons()).containsExactly("spring");
        // A later file that names none of them keeps them: an admin lowers a rank, nothing else.
        event("a.json", """
                { "id": "test:stars", "rank": -5 }
                """);
        SkyEvent lowered = files().events().getFirst().change().apply(Optional.of(read));
        assertThat(lowered.atLeast()).isEqualTo(7);
        assertThat(lowered.moon()).isEqualTo(read.moon());
        assertThat(lowered.seasons()).isEqualTo(read.seasons());
        assertThat(lowered.rank()).isEqualTo(-5);
    }

    @Test
    void aModCanGiveTheTextOfAFile() {
        assertThat(files().event("""
                                { "id": "test:stars", "name": "Stars", "when": "night" }""").id()).isEqualTo("test:stars");
        assertThatThrownBy(() -> files().event("{ \"id\": \"test:stars\", \"moon\": [\"blue\"] }"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("moon");
        assertThatThrownBy(() -> files().event("{ \"id\": \"test:stars\", \"enabled\": false }"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aFileThatNamesNothingChangesNothing() throws IOException {
        SkyEvent unusual = new SkyEvent(
                "test:moon",
                "Moon",
                SkyMoment.LUNAR_ECLIPSE,
                0.5,
                Set.of("test:rock"),
                30,
                Optional.of("Red_Sky"),
                5,
                false);
        event("moon.json", "{ \"id\": \"test:moon\" }");

        assertThat(changed(unusual)).isEqualTo(unusual);
    }

    @Test
    void aNewEventNeedsItsNameAndItsMoment() throws IOException {
        event("a.json", """
                { "id": "test:stars", "when": "night" }
                """);
        event("b.json", """
                { "id": "test:stars", "name": "Stars" }
                """);

        assertThat(files().events())
                .hasSize(2)
                .allSatisfy(change -> assertThatIllegalArgumentException()
                        .isThrownBy(() -> change.change().apply(Optional.empty())));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{ \"id\": \"test:moon\", \"chanse\": 1 }",
                "{ \"id\": \"test:moon\", \"when\": \"sometimes\" }",
                "{ \"id\": \"test:moon\", \"when\": \"FULL_MOON\" }",
                "{ \"id\": \"test:moon\", \"minutes\": 1.5 }",
                "{ \"id\": \"test:moon\", \"rank\": 99999999999 }",
                "{ \"id\": \"test:moon\", \"chance\": \"1\" }",
                "{ \"id\": \"test:moon\", \"places\": \"test:rock\" }",
                "{ \"id\": \"test:moon\", \"places\": [1] }",
                "{ \"id\": \"test:moon\", \"warn\": \"no\" }",
                "{ \"chance\": 1 }",
                "[]",
                "{ \"id\": "
            })
    void aBrokenFileIsReportedAndTheOthersStay(String text) throws IOException {
        event("broken.json", text);
        event("good.json", """
                { "id": "test:moon", "rank": 7 }
                """);

        List<EntryChange<SkyEvent>> events = files().events();

        assertThat(events).extracting(EntryChange::file).containsExactly("good.json");
        assertThat(log.contains("sky_events/broken.json")).isTrue();
    }

    @Test
    void aFileThatWouldMakeAWrongEventIsRefusedWhenItIsApplied() throws IOException {
        event("moon.json", """
                { "id": "test:moon", "places": ["test:rock"] }
                """);

        EntryChange<SkyEvent> change = files().events().getFirst();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> change.change().apply(Optional.of(ORIGINAL)))
                .withMessageContaining("test:rock");
    }

    @Test
    void filesComeInTheOrderOfTheirNamesAndOthersAreLeftAlone() throws IOException {
        // Windows lists a before B by itself, so only our own order puts the capital letter first.
        event("a.json", "{ \"id\": \"test:a\" }");
        event("B.json", "{ \"id\": \"test:b\" }");
        event("notes.txt", "not for us");

        assertThat(files().events()).extracting(EntryChange::file).containsExactly("B.json", "a.json");
        assertThat(log.lines).isEmpty();
    }

    @Test
    void aSetOfSeasonsIsRead() throws IOException {
        write("seasons", "two.json", """
                { "id": "test:two", "seasons": [
                    { "id": "wet", "name": "Wet", "share": 1, "crops": 2 },
                    { "id": "dry", "name": "Dry", "share": 3 } ] }
                """);

        assertThat(files().seasons().getFirst().change().apply(Optional.empty()))
                .isEqualTo(new SeasonSet(
                        "test:two", List.of(new Season("wet", "Wet", 1, 2), new Season("dry", "Dry", 3, 1))));
    }

    @Test
    void theAdminsListReplacesTheSeasonsOfAKnownSet() throws IOException {
        write("seasons", "two.json", """
                { "id": "test:two", "seasons": [ { "id": "dry", "name": "Dry", "share": 1 } ] }
                """);
        SeasonSet original = new SeasonSet("test:two", List.of(new Season("wet", "Wet", 1, 2)));

        assertThat(files().seasons()
                        .getFirst()
                        .change()
                        .apply(Optional.of(original))
                        .seasons())
                .extracting(Season::id)
                .containsExactly("dry");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{ \"id\": \"test:two\" }",
                "{ \"id\": \"test:two\", \"seasons\": [] }",
                "{ \"id\": \"test:two\", \"days\": 9, \"seasons\": [ { \"id\": \"dry\", \"name\": \"Dry\", \"share\": 1 } ] }",
                "{ \"id\": \"test:two\", \"seasons\": [ { \"id\": \"dry\", \"name\": \"Dry\" } ] }",
                "{ \"id\": \"test:two\", \"seasons\": [ { \"id\": \"dry\", \"name\": \"Dry\", \"share\": 1, \"days\": 9 } ] }",
                "{ \"id\": \"test:two\", \"seasons\": [ { \"id\": \"dry\", \"name\": \"Dry\", \"share\": 1, \"crops\": 0 } ] }",
                "{ \"id\": \"two\", \"seasons\": [ { \"id\": \"dry\", \"name\": \"Dry\", \"share\": 1 } ] }"
            })
    void aBrokenSetIsReported(String text) throws IOException {
        write("seasons", "broken.json", text);

        assertThat(files().seasons()).isEmpty();
        assertThat(log.contains("seasons/broken.json")).isTrue();
    }

    private SkyEvent changed(SkyEvent original) {
        return files().events().getFirst().change().apply(Optional.of(original));
    }

    private JsonSkyFiles files() {
        return new JsonSkyFiles(folder, log);
    }

    private void event(String name, String text) throws IOException {
        write("sky_events", name, text);
    }

    private void write(String kind, String name, String text) throws IOException {
        Files.createDirectories(folder.resolve(kind));
        Files.writeString(folder.resolve(kind).resolve(name), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"storm", "aurora", "meteors"})
    void anEventWithAKindNeedsAWeatherOrNothingWouldBeSeen(String kind) throws IOException {
        event(
                "new.json",
                "{ \"id\": \"test:new\", \"name\": \"New\", \"when\": \"night\", " + "\"kind\": \"multiversaltale:"
                        + kind + "\" }");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> files().events().getFirst().change().apply(Optional.empty()))
                .withMessage("an event with a kind needs a weather");
    }
}
