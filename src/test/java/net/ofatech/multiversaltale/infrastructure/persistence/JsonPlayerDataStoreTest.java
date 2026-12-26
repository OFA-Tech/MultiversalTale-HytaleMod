package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonPlayerDataStoreTest {

    @TempDir
    Path folder;

    private final PlayerId player = PlayerId.of(UUID.randomUUID());

    @Test
    void persistsOnFlushAndReloads() {
        Path file = folder.resolve("data/players.json");
        JsonPlayerDataStore store = new JsonPlayerDataStore(file, new RecordingLog());
        store.put(player, "key", "value");
        assertThat(file).doesNotExist();

        store.flush();

        assertThat(file).exists();
        assertThat(new JsonPlayerDataStore(file, new RecordingLog()).get(player, "key"))
                .contains("value");
    }

    @Test
    void theFileCarriesItsVersion() throws Exception {
        Path file = folder.resolve("players.json");
        JsonPlayerDataStore store = new JsonPlayerDataStore(file, new RecordingLog());

        store.put(player, "key", "value");
        store.flush();

        assertThat(Files.readString(file)).contains("\"version\": 1");
        assertThat(new JsonPlayerDataStore(file, new RecordingLog()).get(player, "key"))
                .contains("value");
    }

    @Test
    void aFileFromBeforeVersionsIsReadAndACopyKept() throws Exception {
        Path file = folder.resolve("players.json");
        String old = "{\"" + player.value() + "\": {\"key\": \"value\"}}";
        Files.writeString(file, old);

        JsonPlayerDataStore store = new JsonPlayerDataStore(file, new RecordingLog());

        assertThat(store.get(player, "key")).contains("value");
        assertThat(folder.resolve("players.json.v0")).hasContent(old);
    }

    @Test
    void aFileFromANewerVersionIsNeverWrittenOver() throws Exception {
        Path file = folder.resolve("players.json");
        String newer = "{\"version\": 2, \"players\": {}}";
        Files.writeString(file, newer);
        RecordingLog log = new RecordingLog();

        JsonPlayerDataStore store = new JsonPlayerDataStore(file, log);
        store.put(player, "key", "value");
        store.flush();

        assertThat(file).hasContent(newer);
        assertThat(log.contains("newer version")).isTrue();
    }

    @Test
    void validJsonOfAnotherShapeIsMovedAside() throws Exception {
        for (String odd : new String[] {"[1]", "{\"version\": 1, \"players\": 5}", "{\"version\": 1}"}) {
            Path file = folder.resolve("players.json");
            Files.writeString(file, odd);
            RecordingLog log = new RecordingLog();

            new JsonPlayerDataStore(file, log);

            assertThat(file).doesNotExist();
            assertThat(log.contains("Could not read player data")).isTrue();
        }
    }

    @Test
    void aBadlyShapedPlayerEntryCostsOnlyThatEntry() throws Exception {
        Path file = folder.resolve("players.json");
        String found = "{\"version\": 1, \"players\": {\"nobody\": {\"key\": \"x\"}, \"" + UUID.randomUUID()
                + "\": 5, \"" + player.value() + "\": {\"key\": \"value\"}}}";
        Files.writeString(file, found);
        RecordingLog log = new RecordingLog();

        JsonPlayerDataStore store = new JsonPlayerDataStore(file, log);

        assertThat(store.get(player, "key")).contains("value");
        assertThat(folder.resolve("players.json.skipped")).hasContent(found);
        assertThat(log.lines).singleElement().asString().contains("WARN Skipped 2 ", " of 2 players", ".skipped");
    }

    @Test
    void aBadValueCostsOnlyThatValue() throws Exception {
        Path file = folder.resolve("players.json");
        String found =
                "{\"" + player.value() + "\": {\"a\": {}, \"b\": [1], \"c\": null, \"number\": 5, \"key\": \"value\"}}";
        Files.writeString(file, found);
        RecordingLog log = new RecordingLog();

        JsonPlayerDataStore store = new JsonPlayerDataStore(file, log);

        assertThat(store.get(player, "key")).contains("value");
        assertThat(store.get(player, "number")).contains("5");
        assertThat(store.get(player, "a")).isEmpty();
        assertThat(log.lines).singleElement().asString().contains("Skipped 3 ", " of 1 players");
    }

    @Test
    void theNextSaveKeepsWhatLoadedAndTheCopyKeepsTheOriginal() throws Exception {
        Path file = folder.resolve("players.json");
        String found = "{\"version\": 1, \"players\": {\"" + player.value() + "\": {\"bad\": {}, \"key\": \"value\"}}}";
        Files.writeString(file, found);

        JsonPlayerDataStore store = new JsonPlayerDataStore(file, new RecordingLog());
        store.put(player, "new", "1");
        store.flush();

        assertThat(folder.resolve("players.json.skipped")).hasContent(found);
        JsonPlayerDataStore again = new JsonPlayerDataStore(file, new RecordingLog());
        assertThat(again.get(player, "key")).contains("value");
        assertThat(again.get(player, "new")).contains("1");
    }

    @Test
    void anEarlierCopyIsNeverWrittenOverAndTheSameFileIsCopiedOnce() throws Exception {
        Path file = folder.resolve("players.json");
        Files.writeString(folder.resolve("players.json.skipped"), "earlier");
        String found = "{\"nobody\": {}}";
        Files.writeString(file, found);

        new JsonPlayerDataStore(file, new RecordingLog());
        new JsonPlayerDataStore(file, new RecordingLog());

        assertThat(folder.resolve("players.json.skipped")).hasContent("earlier");
        assertThat(folder.resolve("players.json.skipped-2")).hasContent(found);
        assertThat(folder.resolve("players.json.skipped-3")).doesNotExist();
    }

    @Test
    void manyBrokenFilesInARowAreAllMovedAside() throws Exception {
        Path file = folder.resolve("players.json");
        for (int i = 0; i < 50; i++) {
            Files.writeString(file, "[1]");

            new JsonPlayerDataStore(file, new RecordingLog());

            assertThat(file).doesNotExist();
        }
    }

    @Test
    void startsEmptyWhenTheFileIsCorrupt() throws Exception {
        Path file = folder.resolve("players.json");
        Files.writeString(file, "{ not json");
        RecordingLog log = new RecordingLog();

        JsonPlayerDataStore store = new JsonPlayerDataStore(file, log);

        assertThat(store.get(player, "key")).isEmpty();
        assertThat(log.contains("Could not read player data")).isTrue();
        assertThat(file).doesNotExist();
        try (var files = Files.list(folder)) {
            assertThat(files)
                    .singleElement()
                    .satisfies(broken -> assertThat(broken).hasContent("{ not json"));
        }
    }

    @Test
    void neverWritesOverAFileItCouldNotOpen() throws Exception {
        Path file = folder.resolve("players.json");
        Files.createDirectory(file);
        RecordingLog log = new RecordingLog();

        JsonPlayerDataStore store = new JsonPlayerDataStore(file, log);
        store.put(player, "key", "value");
        store.flush();

        assertThat(file).isDirectory();
        assertThat(log.contains("was not saved")).isTrue();
    }
}
