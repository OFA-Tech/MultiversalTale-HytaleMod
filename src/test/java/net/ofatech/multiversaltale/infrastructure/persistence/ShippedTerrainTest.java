package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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
            JsonObject place = read(sheet);
            if (place.has("place") && !place.get("place").getAsBoolean()) {
                continue;
            }
            String terrain = place.getAsJsonObject("world").get("terrain").getAsString();
            if (terrain.equals("none")) {
                continue;
            }
            Path structure = GENERATOR.resolve("WorldStructures/" + terrain + ".json");
            assertThat(structure).exists();
            String biome = read(structure).get("DefaultBiome").getAsString();
            assertThat(GENERATOR.resolve("Biomes/" + biome + ".json")).exists();
        }
    }

    @Test
    void theMoonIsGreyHillsOfBasaltAndStoneOnBedrockWithoutWater() throws IOException {
        JsonObject moon = biome("MT_Moon");

        assertThat(strings(moon, "Solid"))
                .containsExactlyInAnyOrder("Rock_Bedrock", "Rock_Basalt", "Rock_Stone", "Empty");
        assertThat(strings(moon, "Fluid")).isEmpty();
        assertThat(colour(moon)).satisfies(rgb -> assertThat(rgb).containsOnly(rgb[0]));
        assertThat(hills(moon)).isGreaterThan(4);
    }

    @Test
    void iosLavaLiesOnlyInTheLowPlacesOfItsDarkYellowGround() throws IOException {
        JsonObject io = biome("MT_Io");
        int base = read(GENERATOR.resolve("WorldStructures/MT_Io.json"))
                .getAsJsonArray("Framework")
                .get(0)
                .getAsJsonObject()
                .getAsJsonArray("Entries")
                .get(0)
                .getAsJsonObject()
                .get("Value")
                .getAsInt();
        JsonObject lava = io.getAsJsonObject("MaterialProvider")
                .getAsJsonObject("Empty")
                .getAsJsonArray("Queue")
                .get(0)
                .getAsJsonObject();

        assertThat(strings(io, "Solid"))
                .containsExactlyInAnyOrder("Rock_Bedrock", "Soil_Ash", "Rock_Volcanic", "Empty");
        assertThat(strings(io, "Fluid")).containsExactly("Lava_Source");
        assertThat(strings(lava, "Fluid")).containsExactly("Lava_Source");
        // Under the middle height, and above the deepest dips, so there is some.
        assertThat(lava.get("TopY").getAsInt()).isLessThan(base).isGreaterThan(base - (int) hills(io));
        int[] rgb = colour(io);
        assertThat(rgb[2]).isLessThan(rgb[1]).isLessThan(rgb[0]);
    }

    private static JsonObject biome(String name) throws IOException {
        return read(GENERATOR.resolve("Biomes/" + name + ".json"));
    }

    /** Every text under a key of this name, wherever it stands. */
    private static Set<String> strings(JsonElement in, String key) {
        Set<String> found = new HashSet<>();
        if (in.isJsonArray()) {
            in.getAsJsonArray().forEach(one -> found.addAll(strings(one, key)));
        } else if (in.isJsonObject()) {
            in.getAsJsonObject().entrySet().forEach(entry -> {
                if (entry.getKey().equals(key) && entry.getValue().isJsonPrimitive()) {
                    found.add(entry.getValue().getAsString());
                }
                found.addAll(strings(entry.getValue(), key));
            });
        }
        return found;
    }

    private static int[] colour(JsonObject biome) {
        String hex = biome.getAsJsonObject("TintProvider").get("Color").getAsString();
        return new int[] {
            Integer.parseInt(hex.substring(1, 3), 16),
            Integer.parseInt(hex.substring(3, 5), 16),
            Integer.parseInt(hex.substring(5, 7), 16)
        };
    }

    /** Blocks the ground rises and falls around its middle height: the noise's share of the height curve. */
    private static double hills(JsonObject biome) {
        var inputs = biome.getAsJsonObject("Terrain").getAsJsonObject("Density").getAsJsonArray("Inputs");
        double curve = inputs.get(0)
                .getAsJsonObject()
                .getAsJsonObject("Curve")
                .getAsJsonArray("Points")
                .get(1)
                .getAsJsonObject()
                .get("In")
                .getAsDouble();
        return curve * inputs.get(1).getAsJsonObject().get("ToMax").getAsDouble();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "es-ES", "pt-BR"})
    void everySheetHasItsNameInEveryLanguage(String language) throws IOException {
        List<String> texts =
                Files.readAllLines(RESOURCES.resolve("Server/Languages/" + language + "/multiversaltale.lang"));
        try (Stream<Path> files = Files.list(RESOURCES.resolve("sheets"))) {
            for (Path sheet : files.toList()) {
                String key = read(sheet).get("name").getAsString().replaceFirst("^multiversaltale\\.", "");
                assertThat(texts).anyMatch(line -> line.startsWith(key + " = "));
            }
        }
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }
}
