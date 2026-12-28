package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.application.sky.SkyEntries;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeSkyFiles;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlaceServiceTest {

    @TempDir
    Path folder;

    private final RecordingLog log = new RecordingLog();

    private final Places places = TestPlaces.all();
    private final PlaceWorlds worlds = new PlaceWorlds(
            places,
            place -> CompletableFuture.failedFuture(new IllegalStateException("no such terrain")),
            log,
            new FakeClock());
    private final PlaceService service = new PlaceService(places, worlds, null, (player, node) -> false, null);

    private PlaceService registerable() {
        Places registerable = Places.withoutOwners(new PlaceFiles(PlaceFiles.shipped(), folder, log));
        PlaceWorlds registerableWorlds =
                new PlaceWorlds(registerable, place -> CompletableFuture.completedFuture(null), log, new FakeClock());
        SkyEntries registerableSkies = new SkyEntries(new FakeSkyFiles(), log, new FakeClock());
        return new PlaceService(registerable, registerableWorlds, registerableSkies, (player, node) -> true, null);
    }

    @Test
    void reloadReadsTheChangedSheetFromDiskAndShowsItThroughTheApi() throws IOException {
        FakeSkyFiles skyFiles = new FakeSkyFiles();
        Places reloadable = Places.withoutOwners(new PlaceFiles(PlaceFiles.shipped(), folder, log));
        PlaceWorlds reloadableWorlds =
                new PlaceWorlds(reloadable, place -> CompletableFuture.completedFuture(null), log, new FakeClock());
        SkyEntries reloadableSkies = new SkyEntries(skyFiles, log, new FakeClock());
        PlaceService reloadService =
                new PlaceService(reloadable, reloadableWorlds, reloadableSkies, (player, node) -> true, null);

        PlayerId player = new PlayerId(UUID.randomUUID());

        PlaceSheet before = reloadService.get("multiversaltale:moon").orElseThrow();
        String originalName = before.name();
        int skyReadsBefore = skyFiles.reads;

        Files.writeString(folder.resolve("moon.json"), "{ \"name\": \"Renamed Moon\" }");

        assertThat(reloadService.reload(player).isSuccess()).isTrue();

        PlaceSheet after = reloadService.get("multiversaltale:moon").orElseThrow();
        assertThat(after.name()).isEqualTo("Renamed Moon");
        assertThat(after.name()).isNotEqualTo(originalName);
        assertThat(skyFiles.reads).isGreaterThan(skyReadsBefore);
    }

    @Test
    void noOtherModAddsAPlaceUnderOurId() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.register("multiversaltale", 0, "{}"))
                .hasMessage("the mod id multiversaltale is ours");
    }

    @Test
    void aModsOwnSheetAppearsAndVanishesWhenClosed() {
        PlaceService registerService = registerable();

        var subscription = registerService.register("mymod", 0, """
                {"id":"mymod:rock","name":"Rock","world":{"terrain":"Rock","weather":"Rock_Sky"}}
                """);

        assertThat(registerService.list()).extracting(PlaceSheet::id).contains("mymod:rock");
        assertThat(registerService.get("mymod:rock")).isPresent();
        assertThat(registerService.get("mymod:rock").orElseThrow().name()).isEqualTo("Rock");

        subscription.close();

        assertThat(registerService.list()).extracting(PlaceSheet::id).doesNotContain("mymod:rock");
        assertThat(registerService.get("mymod:rock")).isEmpty();
    }

    @Test
    void aBadSheetThrowsThroughTheApi() {
        PlaceService registerService = registerable();

        assertThatThrownBy(() -> registerService.register("mymod", 0, """
                {"id":"mymod:bad","name":"Bad","world":{"terrain":"Rock","weather":"Rock_Sky"},
                 "gravity":{"value":3}}
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .message()
                .contains("gravity");
        assertThat(registerService.list()).extracting(PlaceSheet::id).doesNotContain("mymod:bad");
    }

    @Test
    void listsThePlacesAndSaysWhyOneCannotBeOpened() {
        worlds.open(places.get("test:fog").orElseThrow());

        assertThat(service.list()).extracting(PlaceSheet::id).isEqualTo(List.of("test:fog", "test:green", "test:moon"));
        assertThat(service.whyUnavailable("test:fog")).contains("no such terrain");
        assertThat(service.whyUnavailable("test:moon")).isEmpty();
        assertThat(service.whyUnavailable("test:nowhere")).isEmpty();
    }

    @Test
    void onlyAPlayerWithTheRightReloads() {
        assertThat(service.reload(new PlayerId(UUID.randomUUID())).isFailure()).isTrue();
    }

    @Test
    void problemsNamesABrokenSheetAfterReload() throws IOException {
        PlaceService reloadService = registerable();

        PlayerId player = new PlayerId(UUID.randomUUID());
        assertThat(reloadService.reload(player).isSuccess()).isTrue();

        Files.writeString(folder.resolve("moon.json"), "{ this is not valid json");

        assertThat(reloadService.reload(player).isSuccess()).isTrue();

        assertThat(reloadService.problems())
                .extracting(problem -> problem.file())
                .contains("moon.json");
    }
}
