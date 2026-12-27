package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.containers.VoxelContainer;
import com.hypixel.hytale.builtin.hytalegenerator.engine.chunkgenerator.StagedChunkGenerator;
import com.hypixel.hytale.builtin.hytalegenerator.math.NodeFunction;
import com.hypixel.hytale.builtin.hytalegenerator.math.Normalizer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Shipped world structures, biome ground and material codecs. */
class ShippedTerrainTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path GENERATOR = RESOURCES.resolve("Server/HytaleGenerator");
    private static final int BOTTOM =
            StagedChunkGenerator.WORLD_MIN_Y_CONTAINER_GRID << VoxelContainer.CONTAINER_SIZE_BITS;
    private static final int TOP_EXCLUSIVE =
            StagedChunkGenerator.WORLD_MAX_Y_CONTAINER_GRID << VoxelContainer.CONTAINER_SIZE_BITS;
    // Hytale 0.8.3 AssetManager registers layers separately from material providers.
    private static final Set<String> LAYER_TYPES =
            Set.of("ConstantThickness", "NoiseThickness", "RangeThickness", "WeightedThickness");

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

    @ParameterizedTest
    @MethodSource("shippedBiomes")
    void biomeHasGroundBelowItsBaseAndAirAboveItsHills(Path file) throws IOException {
        JsonObject biome = read(file);
        String filename = file.getFileName().toString();
        JsonObject structure = read(GENERATOR.resolve("WorldStructures").resolve(filename));
        assertThat(structure.get("DefaultBiome").getAsString())
                .isEqualTo(filename.substring(0, filename.length() - ".json".length()));
        double base = baseHeight(structure);
        assertThat(base).isGreaterThan(BOTTOM).isLessThanOrEqualTo(TOP_EXCLUSIVE - 1);
        JsonObject terrain = biome.getAsJsonObject("Terrain");
        assertThat(terrain.get("Type").getAsString()).isEqualTo("DAOTerrain");
        Density density = density(terrain.getAsJsonObject("Density"));

        // Noise is 2D: use its lowest possible value to find ground even in the deepest dip.
        assertThat(IntStream.range(BOTTOM, (int) Math.ceil(base)).anyMatch(y -> density.at(y - base, -1) > 0))
                .as("%s: some ground below base Y=%s even at minimum noise", filename, base)
                .isTrue();

        // With neutral noise the surface cannot exceed Base. At maximum noise the hill may
        // rise past Base, but once its density is non-positive it must stay clear up to the world roof.
        boolean abovePeaks = false;
        for (int y = (int) Math.ceil(base); y < TOP_EXCLUSIVE; y++) {
            assertThat(density.at(y - base, 0))
                    .as("%s: density at Y=%s with neutral noise", filename, y)
                    .isLessThanOrEqualTo(0);
            double peakDensity = density.at(y - base, 1);
            if (abovePeaks || y == TOP_EXCLUSIVE - 1) {
                assertThat(peakDensity)
                        .as("%s: density above the hills at Y=%s with maximum noise", filename, y)
                        .isLessThanOrEqualTo(0);
            }
            abovePeaks |= peakDensity <= 0;
        }
    }

    @ParameterizedTest
    @MethodSource("shippedBiomes")
    void biomeMaterialTypesAreRegisteredForTheirPositions(Path file) throws IOException {
        checkProvider(read(file).getAsJsonObject("MaterialProvider"), file.getFileName() + ":MaterialProvider");
    }

    private static void checkProvider(JsonObject provider, String path) {
        String type = provider.get("Type").getAsString();
        // The material provider registrations and their child codec positions in Hytale 0.8.3.
        switch (type) {
            case "Constant", "Transparent", "Imported", "Graph" -> {}
            case "Solidity" -> {
                checkProvider(provider.getAsJsonObject("Solid"), path + ".Solid");
                checkProvider(provider.getAsJsonObject("Empty"), path + ".Empty");
            }
            case "SimpleHorizontal", "Striped", "DownwardDepth", "DownwardSpace", "UpwardDepth", "UpwardSpace" ->
                checkProvider(provider.getAsJsonObject("Material"), path + ".Material");
            case "Queue" -> checkMaterialArray(provider, "Queue", path, false);
            case "SpaceAndDepth" -> checkMaterialArray(provider, "Layers", path, true);
            case "FieldFunction", "TerrainDensity" -> checkMaterialArray(provider, "Delimiters", path, false);
            case "Weighted" -> checkMaterialArray(provider, "WeightedMaterials", path, false);
            default -> throw new AssertionError(path + ": unregistered material provider Type " + type);
        }
    }

    private static void checkMaterialArray(JsonObject provider, String key, String path, boolean layers) {
        var entries = provider.getAsJsonArray(key);
        for (int index = 0; index < entries.size(); index++) {
            JsonObject entry = entries.get(index).getAsJsonObject();
            String position = path + "." + key + "[" + index + "]";
            if (layers) {
                assertThat(entry.get("Type").getAsString())
                        .as("%s: Hytale's registered SpaceAndDepth layer types", position)
                        .isIn(LAYER_TYPES);
            }
            if (key.equals("Queue")) {
                checkProvider(entry, position);
            } else {
                checkProvider(entry.getAsJsonObject("Material"), position + ".Material");
            }
        }
    }

    private static List<Path> shippedBiomes() throws IOException {
        try (Stream<Path> files = Files.walk(GENERATOR.resolve("Biomes"))) {
            return files.filter(Files::isRegularFile)
                    .filter(file -> file.toString().endsWith(".json"))
                    .sorted()
                    .toList();
        }
    }

    private static double baseHeight(JsonObject structure) {
        for (JsonElement element : structure.getAsJsonArray("Framework")) {
            JsonObject constants = element.getAsJsonObject();
            if (!constants.get("Type").getAsString().equals("DecimalConstants")) {
                continue;
            }
            for (JsonElement entry : constants.getAsJsonArray("Entries")) {
                JsonObject constant = entry.getAsJsonObject();
                if (constant.get("Name").getAsString().equals("Base")) {
                    return constant.get("Value").getAsDouble();
                }
            }
        }
        throw new AssertionError("No Base height for " + structure.get("DefaultBiome"));
    }

    private interface Density {
        double at(double distanceFromBase, double noise);
    }

    // Evaluate the shipped density shapes at the bounds and midpoint of the raw 2D noise range.
    // A new density shape must add its own evaluation rather than silently bypass these checks.
    private static Density density(JsonObject node) {
        return switch (node.get("Type").getAsString()) {
            case "Constant" -> {
                double value = node.get("Value").getAsDouble();
                yield (distance, noise) -> value;
            }
            case "Sum" -> {
                List<Density> inputs = node.getAsJsonArray("Inputs").asList().stream()
                        .map(input -> density(input.getAsJsonObject()))
                        .toList();
                yield (distance, noise) -> inputs.stream()
                        .mapToDouble(input -> input.at(distance, noise))
                        .sum();
            }
            case "CurveMapper" -> {
                JsonObject input = node.getAsJsonArray("Inputs").get(0).getAsJsonObject();
                assertThat(input.get("Type").getAsString()).isEqualTo("BaseHeight");
                assertThat(input.get("BaseHeightName").getAsString()).isEqualTo("Base");
                assertThat(!input.has("Distance") || input.get("Distance").getAsBoolean())
                        .as("BaseHeight must measure distance from Base")
                        .isTrue();
                JsonObject curve = node.getAsJsonObject("Curve");
                assertThat(curve.get("Type").getAsString()).isEqualTo("Manual");
                NodeFunction.TailMode tail = curve.has("TailMode")
                        ? NodeFunction.TailMode.valueOf(curve.get("TailMode").getAsString())
                        : NodeFunction.TailMode.Constant;
                NodeFunction function = new NodeFunction(tail);
                for (JsonElement element : curve.getAsJsonArray("Points")) {
                    JsonObject point = element.getAsJsonObject();
                    function.addPoint(
                            point.get("In").getAsDouble(), point.get("Out").getAsDouble());
                }
                yield (distance, noise) -> function.get(distance);
            }
            case "Normalizer" -> {
                JsonObject input = node.getAsJsonArray("Inputs").get(0).getAsJsonObject();
                assertThat(input.get("Type").getAsString()).isEqualTo("SimplexNoise2D");
                double fromMin = node.get("FromMin").getAsDouble();
                double fromMax = node.get("FromMax").getAsDouble();
                double toMin = node.get("ToMin").getAsDouble();
                double toMax = node.get("ToMax").getAsDouble();
                assertThat(fromMax).isGreaterThan(fromMin);
                assertThat(toMax).isGreaterThanOrEqualTo(toMin);
                yield (distance, noise) -> Normalizer.normalize(fromMin, fromMax, toMin, toMax, noise);
            }
            default -> throw new AssertionError("Unsupported shipped density: " + node);
        };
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
