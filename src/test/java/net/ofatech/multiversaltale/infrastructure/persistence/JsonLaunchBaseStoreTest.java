package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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
    void leavesAFileItCannotReadAsItIs() throws IOException {
        Path file = folder.resolve("launch-bases.json");
        Files.writeString(file, "not json {");

        JsonLaunchBaseStore store = new JsonLaunchBaseStore(folder, new RecordingLog());

        assertFalse(store.readable());
        assertFalse(store.keep(base));
        assertEquals("not json {", Files.readString(file));
    }
}
