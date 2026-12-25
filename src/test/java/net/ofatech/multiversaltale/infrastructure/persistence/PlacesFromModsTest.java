package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The places of other mods, with the real files. */
class PlacesFromModsTest {

    @TempDir
    Path folder;

    private final RecordingLog log = new RecordingLog();

    private OwnerFiles owners;

    /** Worlds whose folder cannot be read at the moment. */
    private final Set<String> locked = new HashSet<>();

    private final Set<String> loaded = new HashSet<>();

    private Path folderOf(String world) {
        if (locked.contains(world)) {
            throw new IllegalStateException("locked: " + world);
        }
        return folder.resolve("worlds").resolve(world);
    }

    private Path ownerFile(String world) {
        return folder.resolve("worlds").resolve(world).resolve(OwnerFiles.FILE);
    }

    private Places places() {
        owners = new OwnerFiles(this::folderOf, loaded::contains);
        return new Places(new PlaceFiles(PlaceFiles.shipped(), folder.resolve("places"), log), owners);
    }

    private static String sheet(String id, String terrain) {
        return """
                {
                  "id": "%s",
                  "name": "places.test.name",
                  "world": { "terrain": "%s", "weather": "Sky" },
                  "gravity": { "value": 3, "unit": "m/s2", "rule": "ours" },
                  "dayLength": { "value": 1, "unit": "earth days", "rule": "ours" }
                }
                """.formatted(id, terrain);
    }

    private static String terrain(Places places, String id) {
        return places.get(id).map(PlaceSheet::terrain).orElse("none");
    }

    /** Makes the world as travelling there the first time does. */
    private void make(Places places, String id) {
        PlaceSheet place = places.get(id).orElseThrow();
        places.claimWorld(place);
        write(folder.resolve("worlds").resolve(place.worldName()).resolve("config.json"), "{}");
    }

    private static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> problemFiles(Places places) {
        return places.problems().stream().map(PlaceCatalog.Problem::file).toList();
    }

    @Test
    void aPlaceOfAModIsAPlaceUntilItIsTakenOut() {
        Places places = places();

        Subscription mars = places.register("mars", 0, sheet("mars:mars", "Red"));

        assertThat(places.in("mars_mars")).isPresent();
        assertThat(places.body("mars:mars")).isPresent();
        mars.close();
        assertThat(places.get("mars:mars")).isEmpty();
        assertThat(places.get("multiversaltale:moon")).isPresent();
    }

    @Test
    void aWrongSheetIsRefusedWithTheFieldAndTouchesNoOtherPlace() {
        Places places = places();
        places.register("mars", 0, sheet("mars:mars", "Red"));

        assertThatThrownBy(() ->
                        places.register("bad", 0, sheet("bad:rock", "Rock").replace("\"value\": 3", "\"value\": -3")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("gravity");
        assertThatThrownBy(() -> places.register("bad", 0, "{ no"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JSON");

        assertThat(places.all())
                .extracting(PlaceSheet::id)
                .contains("mars:mars", "multiversaltale:moon")
                .doesNotContain("bad:rock");
    }

    @Test
    void ourIdsAndOurWorldNamesAreNotForOtherMods() {
        Places places = places();

        for (String id : List.of("multiversaltale:moon", "multiversaltale:other", "multiversaltale_open:space")) {
            assertThatThrownBy(() -> places.register("evil", 100, sheet(id, "Evil")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(id);
        }
    }

    /** So the permission of one place, mod.name, is never also that of another. */
    @Test
    void anIdWithADotIsRefused() {
        assertThatThrownBy(() -> places().register("a", 0, sheet("a.b:c", "One")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id");
    }

    @Test
    void whileThereIsNoWorldThePriorityAndThenTheAlphabetDecide() {
        Places places = places();
        places.register("zed", 0, sheet("x:rock", "Zed"));
        Subscription abc = places.register("abc", 0, sheet("x:rock", "Abc"));
        assertThat(terrain(places, "x:rock")).isEqualTo("Abc");
        assertThat(places.problems())
                .anySatisfy(problem -> assertThat(problem.reason()).contains("zed", "abc"));
        assertThat(places.problems())
                .extracting(problem -> problem.place().orElse(""))
                .containsExactly("x:rock");

        places.register("top", 1, sheet("x:rock", "Top"));
        assertThat(terrain(places, "x:rock")).isEqualTo("Top");
        abc.close();
        assertThat(terrain(places, "x:rock")).isEqualTo("Top");
    }

    @Test
    void aWorldStaysWithItsModAlsoWhenTheModIsTakenOutAndComesBack() {
        Places places = places();
        Subscription zed = places.register("zed", 0, sheet("x:rock", "Zed"));
        make(places, "x:rock");

        places.register("abc", 100, sheet("x:rock", "Abc"));
        assertThat(terrain(places, "x:rock")).isEqualTo("Zed");

        zed.close();
        assertThat(places.get("x:rock"))
                .as("the other mod gets no world of zed")
                .isEmpty();
        assertThat(places.problems())
                .anySatisfy(problem -> assertThat(problem.reason()).contains("zed", "x_rock"));

        places.register("zed", 0, sheet("x:rock", "Zed"));
        assertThat(terrain(places, "x:rock")).isEqualTo("Zed");
    }

    @Test
    void theOwnerIsStillKnownAfterARestart() {
        Places before = places();
        before.register("zed", 0, sheet("a_b:c", "Zed"));
        make(before, "a_b:c");

        Places after = places();
        after.register("abc", 0, sheet("a:b_c", "Abc"));
        after.register("zed", 0, sheet("a_b:c", "Zed"));

        assertThat(after.get("a_b:c")).isPresent();
        assertThat(after.get("a:b_c")).isEmpty();
        assertThat(after.get("multiversaltale:moon")).isPresent();
        assertThatThrownBy(() -> after.claimWorld(sheetOf(before, "a_b:c", "a:b_c")))
                .isInstanceOf(IllegalStateException.class);
    }

    private PlaceSheet sheetOf(Places known, String owner, String other) {
        Places alone = Places.withoutOwners(new PlaceFiles(PlaceFiles.shipped(), folder.resolve("places"), log));
        alone.register("abc", 0, sheet(other, "Abc"));
        assertThat(known.get(owner)).isPresent();
        return alone.get(other).orElseThrow();
    }

    @Test
    void aWorldThatDoesNotSayWhoseItIsOpensForNoMod() {
        Places places = places();
        places.register("zed", 0, sheet("x:rock", "Zed"));
        make(places, "x:rock");
        PlaceSheet rock = places.get("x:rock").orElseThrow();
        assertThat(owners.isDisputed("x_rock")).isFalse();
        write(folder.resolve("worlds/x_rock").resolve(OwnerFiles.FILE), "damaged");

        assertThatThrownBy(() -> places.claimWorld(rock)).isInstanceOf(IllegalStateException.class);
        places.reload();

        assertThat(owners.isDisputed("x_rock"))
                .as("stays closed at server start too")
                .isTrue();

        assertThat(places.get("x:rock")).isEmpty();
        assertThat(places.problems())
                .anySatisfy(problem -> assertThat(problem.reason()).contains("x_rock"));
    }

    @Test
    void ourOwnWorldWithoutTheFileIsStillOurs() {
        write(folder.resolve("worlds/multiversaltale_moon/config.json"), "{}");
        Places places = places();

        places.claimWorld(places.get("multiversaltale:moon").orElseThrow());

        assertThat(folder.resolve("worlds/multiversaltale_moon").resolve(OwnerFiles.FILE))
                .exists();
    }

    @Test
    void aWorldThatWasNeverFinishedMayBeMadeByAnother() {
        Places places = places();
        Subscription zed = places.register("zed", 0, sheet("x:rock", "Zed"));
        places.claimWorld(places.get("x:rock").orElseThrow());

        places.register("abc", 0, sheet("x:rock", "Abc"));
        assertThat(terrain(places, "x:rock"))
                .as("the one that began it goes on")
                .isEqualTo("Zed");
        zed.close();

        assertThat(terrain(places, "x:rock")).isEqualTo("Abc");
    }

    @Test
    void anAdminsFileChangesAModsPlace() {
        write(folder.resolve("places/mars.mars.json"), """
                { "gravity": { "value": 9, "unit": "m/s2" } }
                """);
        Places places = places();

        places.register("mars", 0, sheet("mars:mars", "Red"));

        assertThat(places.get("mars:mars").orElseThrow().gravity().toString()).contains("9.0");
        places.allModsStarted();
        assertThat(problemFiles(places)).isEmpty();
    }

    /** The Places page keys its rows by id, so no id may come twice. */
    @Test
    void noIdComesTwiceAlsoWhenTwoModsAndAnAdminsFileAskForIt() {
        write(folder.resolve("places/moon.json"), "{ \"id\": \"mars:mars\" }");
        Places places = places();

        places.register("one", 0, sheet("mars:mars", "Red"));
        places.register("two", 0, sheet("mars:mars", "Green"));

        assertThat(places.bodies())
                .extracting(SkyBody::id)
                .contains("multiversaltale:moon", "mars:mars")
                .doesNotHaveDuplicates();
    }

    @Test
    void theAdminsFileOfAPlaceThatIsOffIsNotCalledUnknown() {
        write(folder.resolve("places/a.b_c.json"), "{}");
        Places places = places();
        places.register("zed", 0, sheet("a_b:c", "Zed"));
        places.register("zoo", 0, sheet("a:b_c", "Zoo"));

        places.allModsStarted();

        assertThat(places.problems())
                .extracting(PlaceCatalog.Problem::reason)
                .noneMatch(reason -> reason.contains("no place with this file name"));
    }

    @Test
    void anOrdinaryWorldWithTheNameOfAPlaceIsNotTakenAndTheAdminIsToldWhy() {
        write(folder.resolve("worlds/twilight_forest/config.json"), "{}");
        Places places = places();

        places.register("twilight", 100, sheet("twilight:forest", "Trees"));

        assertThat(places.get("twilight:forest")).isEmpty();
        assertThat(places.problems())
                .anySatisfy(problem -> assertThat(problem.reason()).contains("twilight_forest", OwnerFiles.FILE));
        assertThat(ownerFile("twilight_forest")).doesNotExist();
    }

    @Test
    void aSheetThatIsNotAPlaceNowClaimsNoWorld() {
        Places places = places();
        Subscription zed = places.register("zed", 0, sheet("x:rock", "Zed"));
        PlaceSheet rock = places.get("x:rock").orElseThrow();
        zed.close();

        assertThatThrownBy(() -> places.claimWorld(rock)).isInstanceOf(IllegalStateException.class);
        assertThat(ownerFile("x_rock")).doesNotExist();
    }

    @Test
    void aSheetThatBreaksTheLoadingIsTakenBack() {
        PlaceSource real = new PlaceFiles(PlaceFiles.shipped(), folder.resolve("places"), log);
        Places places = Places.withoutOwners(new PlaceSource() {
            @Override
            public PlaceCatalog load() {
                return real.load();
            }

            @Override
            public String idOf(String sheet) {
                return real.idOf(sheet);
            }

            @Override
            public PlaceCatalog load(List<String> added, Set<String> off, boolean reportUnknown) {
                if (added.stream().anyMatch(sheet -> sheet.contains("Poison"))) {
                    throw new IllegalStateException("cannot load");
                }
                return real.load(added, off, reportUnknown);
            }
        });

        assertThatThrownBy(() -> places.register("bad", 0, sheet("bad:rock", "Poison")))
                .isInstanceOf(IllegalStateException.class);
        places.register("zed", 0, sheet("x:rock", "Zed"));

        assertThat(places.get("x:rock")).isPresent();
    }

    @Test
    void aWorldThatCannotBeReadKeepsOnlyItsOwnPlaceOff() {
        locked.add("x_rock");
        Places places = places();

        places.register("zed", 0, sheet("x:rock", "Zed"));
        places.register("mars", 0, sheet("mars:mars", "Red"));

        assertThat(places.get("x:rock")).isEmpty();
        assertThat(owners.isDisputed("x_rock")).isTrue();
        assertThat(places.get("mars:mars")).isPresent();
    }

    @Test
    void aPlaceThatIsOnStaysOnWhileItsWorldCannotBeRead() {
        Places places = places();
        places.register("zed", 0, sheet("x:rock", "Zed"));
        make(places, "x:rock");
        locked.add("x_rock");

        places.register("abc", 100, sheet("x:rock", "Abc"));

        assertThat(terrain(places, "x:rock")).isEqualTo("Zed");
        assertThat(owners.isDisputed("x_rock")).isFalse();
        assertThatThrownBy(() -> places.claimWorld(places.get("x:rock").orElseThrow()))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void anIdOfMoreThan64CharactersIsRefused() {
        Places places = places();
        places.register("mod", 0, sheet("mod:" + "a".repeat(60), "One"));

        assertThatThrownBy(() -> places.register("mod", 0, sheet("mod:" + "a".repeat(61), "Two")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id");
    }

    @Test
    void aModIdWithAControlCharacterIsRefused() {
        Places places = places();

        for (String modId : List.of("a\rb", "a\nb", "a\tb", "a\0b")) {
            assertThatThrownBy(() -> places.register(modId, 0, sheet("x:rock", "Zed")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void claimingAgainWritesNothing() throws IOException {
        Places places = places();
        places.register("zed", 0, sheet("x:rock", "Zed"));
        make(places, "x:rock");
        FileTime before = FileTime.fromMillis(1_000_000);
        Files.setLastModifiedTime(ownerFile("x_rock"), before);

        places.claimWorld(places.get("x:rock").orElseThrow());

        assertThat(Files.getLastModifiedTime(ownerFile("x_rock"))).isEqualTo(before);
        try (var files = Files.list(ownerFile("x_rock").getParent())) {
            assertThat(files.map(file -> file.getFileName().toString()))
                    .containsExactlyInAnyOrder("config.json", OwnerFiles.FILE);
        }
    }

    @Test
    void aFileCutInTheMiddleOfALetterIsDamagedAndCanBeWrittenAgain() throws IOException {
        Places places = places();
        places.register("zed", 0, sheet("x:rock", "Zed"));
        make(places, "x:rock");
        Files.write(ownerFile("x_rock"), new byte[] {'z', 'e', 'd', '\n', (byte) 0xC3});

        places.reload();

        assertThat(places.problems())
                .singleElement()
                .satisfies(problem -> assertThat(problem.reason()).contains("does not say whose"));
        // Garbled in the mod's name, with the second line whole: no mod is called that.
        Files.write(ownerFile("x_rock"), new byte[] {(byte) 0xC3, '\n', 'x', ':', 'r', 'o', 'c', 'k', '\n'});
        assertThat(owners.read("x_rock").owner()).isEmpty();

        owners.claim("x_rock", new WorldOwners.Owner("zed", "x:rock"));
        assertThat(owners.read("x_rock").owner()).contains(new WorldOwners.Owner("zed", "x:rock"));
    }

    @Test
    void anEmptyOrCutOwnerFileSaysNothingAndIsNamedToTheAdmin() {
        Places places = places();
        places.register("zed", 0, sheet("x:rock", "Zed"));
        make(places, "x:rock");

        for (String cut : List.of("", "zed\n", "zed\nx:ro")) {
            write(ownerFile("x_rock"), cut);
            places.reload();

            assertThat(places.get("x:rock")).as(cut).isEmpty();
            assertThat(places.problems())
                    .as(cut)
                    .singleElement()
                    .satisfies(problem -> assertThat(problem.reason())
                            .contains(OwnerFiles.FILE, "does not say whose")
                            .doesNotContain("x:ro of"));
        }
    }

    @Test
    void aLoadedWorldCountsAsSavedBeforeItHasAFile() {
        Places places = places();
        Subscription zed = places.register("zed", 0, sheet("x:rock", "Zed"));
        places.claimWorld(places.get("x:rock").orElseThrow());
        loaded.add("x_rock");

        places.register("abc", 0, sheet("x:rock", "Abc"));
        zed.close();

        assertThat(places.get("x:rock")).isEmpty();
    }

    @Test
    void aFileWithoutAPlaceIsReportedOnlyOnceAllModsStarted() {
        write(folder.resolve("places/gone.rock.json"), "{}");
        Places places = places();
        assertThat(problemFiles(places)).isEmpty();

        places.allModsStarted();

        assertThat(problemFiles(places)).containsExactly("gone.rock.json");
    }
}
