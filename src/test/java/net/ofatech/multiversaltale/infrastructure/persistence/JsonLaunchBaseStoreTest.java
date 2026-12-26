package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonLaunchBaseStoreTest {

    @TempDir
    private Path folder;

    private final LaunchBase base = new LaunchBase(
            "a1", "mars", new Cell(1, 64, -9), 3, true, LaunchBase.State.PLACING, Optional.of("claim-1"));

    @Test
    void readsBackWhatItSaved() {
        new JsonLaunchBaseStore(folder, new RecordingLog()).keep(base);

        assertEquals(List.of(base), new JsonLaunchBaseStore(folder, new RecordingLog()).all());
    }

    @Test
    void aBadRecordIsWrittenBackAndTheOthersWork() throws IOException {
        Path file = folder.resolve("launch-bases.json");
        Files.writeString(file, "{\"version\": 1, \"bases\": {\"bad\": {\"world\": \"mars\", \"x\": null}}}");
        LaunchBase other =
                new LaunchBase("b2", "mars", new Cell(9, 64, 9), 0, false, LaunchBase.State.STANDING, Optional.empty());
        RecordingLog log = new RecordingLog();

        JsonLaunchBaseStore store = new JsonLaunchBaseStore(folder, log);

        assertTrue(store.readable());
        assertTrue(log.contains("launch base bad "));
        assertTrue(store.keep(base));
        assertTrue(store.keep(other));
        assertTrue(store.forget(base.id()));

        JsonLaunchBaseStore second = new JsonLaunchBaseStore(folder, new RecordingLog());
        assertEquals(List.of(other), second.all());
        assertTrue(second.keep(base));
        assertTrue(Files.readString(file).replaceAll("\\s", "").contains("\"bad\":{\"world\":\"mars\",\"x\":null}"));
    }

    @Test
    void leavesAFileItCannotReadAsItIs() throws IOException {
        Path file = folder.resolve("launch-bases.json");
        Files.writeString(file, "not json {");

        JsonLaunchBaseStore store = new JsonLaunchBaseStore(folder, new RecordingLog());

        assertFalse(store.readable());
        assertFalse(store.keep(base));
        assertEquals("not json {", Files.readString(file));
    }
}
