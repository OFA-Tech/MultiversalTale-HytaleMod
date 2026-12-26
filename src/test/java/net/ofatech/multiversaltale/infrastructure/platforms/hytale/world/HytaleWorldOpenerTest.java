package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonParser;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.VoidWorldGenProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class HytaleWorldOpenerTest {

    @Test
    void openSpaceHasNothingGenerated() throws IOException {
        String terrain = JsonParser.parseString(Files.readString(Path.of("src/main/resources/sheets/open_space.json")))
                .getAsJsonObject()
                .getAsJsonObject("world")
                .get("terrain")
                .getAsString();

        assertThat(HytaleWorldOpener.generator(terrain)).isInstanceOf(VoidWorldGenProvider.class);
    }
}
