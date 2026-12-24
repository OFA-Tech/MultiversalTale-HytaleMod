package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** A place whose terrain or biome file is not shipped could never open. */
class ShippedTerrainTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path GENERATOR = RESOURCES.resolve("Server/HytaleGenerator");

    @Test
    void everySheetsTerrainAndItsBiomeAreShipped() throws IOException {
        List<Path> sheets;
        try (Stream<Path> files = Files.list(RESOURCES.resolve("sheets"))) {
            sheets = files.toList();
        }
        assertThat(sheets).isNotEmpty();

        for (Path sheet : sheets) {
            String terrain = read(sheet).getAsJsonObject("world").get("terrain").getAsString();
            if (terrain.equals("none")) {
                continue;
            }
            Path structure = GENERATOR.resolve("WorldStructures/" + terrain + ".json");
            assertThat(structure).exists();
            String biome = read(structure).get("DefaultBiome").getAsString();
            assertThat(GENERATOR.resolve("Biomes/" + biome + ".json")).exists();
        }
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }
}
