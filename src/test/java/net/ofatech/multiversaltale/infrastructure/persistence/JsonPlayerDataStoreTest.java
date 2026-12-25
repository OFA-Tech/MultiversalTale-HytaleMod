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
        for (String odd : new String[] {"[1]", "{\"version\": 1, \"players\": 5}", "{\"nobody\": {}}"}) {
            Path file = folder.resolve("players.json");
            Files.writeString(file, odd);
            RecordingLog log = new RecordingLog();

            new JsonPlayerDataStore(file, log);

            assertThat(file).doesNotExist();
            assertThat(log.contains("Could not read player data")).isTrue();
        }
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
