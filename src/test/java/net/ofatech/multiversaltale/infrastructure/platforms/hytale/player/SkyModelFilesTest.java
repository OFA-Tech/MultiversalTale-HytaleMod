package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.Test;

class SkyModelFilesTest {

    /** A body we ship without a picture of its own would look like the grey ball of another mod's body. The code asks for
     *  {@code MT_Body_Uranus} and a file with exactly that spelling must exist (case-sensitive compare of the real file
     *  name, not File.exists, which is case-insensitive on Windows). */
    @Test
    void everyPlanetAndMoonOfOursHasItsModelAndPicture() throws Exception {
        var catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        var places = Places.withoutOwners(() -> catalog);
        List<String> names = places.bodies().stream()
                .map(SkyBody::id)
                .filter(id -> id.startsWith("multiversaltale:") && !id.equals("multiversaltale:open_space"))
                .map(id -> id.substring("multiversaltale:".length()))
                .toList();

        assertThat(names).contains("earth", "moon", "pluto");
        Path models = Path.of("src/main/resources/Server/Models/MultiversalTale");
        try (var files = Files.list(models)) {
            Set<String> actual = files.map(p -> p.getFileName().toString()).collect(Collectors.toSet());
            for (String name : names) {
                String key = HytaleSkyModels.of("multiversaltale:" + name);
                assertThat(actual).as(key).contains(key + ".json");
                picture(key);
            }
        }
        picture(HytaleSkyModels.OTHER);
    }

    /** Our art is grey and coloured while the game runs; only pure grey takes the colour. */
    @Test
    void everyPictureOfABodyOrAMoonNightIsPureGrey() throws Exception {
        for (String folder : List.of("VFX/MultiversalTale/Bodies", "Resources/MultiversalTale", "Sky/MoonCycle")) {
            try (var files = Files.list(Path.of("src/main/resources/Common", folder))) {
                for (Path file :
                        files.filter(f -> f.toString().endsWith(".png")).toList()) {
                    for (int argb : pixels(javax.imageio.ImageIO.read(file.toFile()))) {
                        if ((argb >>> 24) != 0) {
                            assertThat((argb >> 16) & 255)
                                    .as(file.toString())
                                    .isEqualTo((argb >> 8) & 255)
                                    .isEqualTo(argb & 255);
                        }
                    }
                }
            }
        }
    }

    @Test
    void theBlockySunIsAsBrightAsTheRoundOne() throws Exception {
        JsonObject round = model("MT_Body_Sun");
        JsonObject cube = model("MT_Blocky_Sun");
        assertThat(cube.get("GradientId")).isEqualTo(round.get("GradientId"));
        assertThat(greys(cube)).isEqualTo(greys(round));
    }

    /** Needs the installed game, which holds the gradients; skipped where there is none. */
    @Test
    void theColouredEarthHasBlueSeaAndGreenLandAndNoCubeGlows() throws Exception {
        Path game = Path.of(
                String.valueOf(System.getenv("APPDATA")), "Hytale/install/release/package/game/latest/Assets.zip");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.exists(game), "no installed game");
        try (var assets = new java.util.zip.ZipFile(game.toFile())) {
            JsonObject sets = json(assets, "Cosmetics/CharacterCreator/GradientSets.json");
            try (var files = Files.list(Path.of("src/main/resources/Server/Models/MultiversalTale"))) {
                for (Path file : files.filter(f -> f.getFileName().toString().startsWith("MT_B"))
                        .toList()) {
                    String name = file.getFileName().toString().replace(".json", "");
                    JsonObject asset = model(name);
                    List<int[]> colours = new java.util.ArrayList<>();
                    for (JsonObject part : parts(asset)) {
                        // Also fails for a gradient the game does not have.
                        var ramp = ramp(assets, sets, part);
                        var most = greys(part).stream().mapToInt(g -> g).max().getAsInt();
                        int rgb = ramp.getRGB(most * ramp.getWidth() / 256, 0);
                        colours.add(new int[] {(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255});
                    }
                    if (name.startsWith("MT_Blocky_") && !name.endsWith("Sun")) {
                        for (int[] c : colours) {
                            assertThat(0.21 * c[0] + 0.72 * c[1] + 0.07 * c[2])
                                    .as(name)
                                    .isLessThan(190);
                        }
                    }
                    if (name.endsWith("Earth")) {
                        assertThat(colours.get(0)[2]).as(name + " sea").isGreaterThan(colours.get(0)[1]);
                        assertThat(colours.get(1)[1]).as(name + " land").isGreaterThan(colours.get(1)[2]);
                        assertThat(colours.get(1)[1]).as(name + " land").isGreaterThan(colours.get(1)[0]);
                    }
                }
            }
        }
    }

    private static int[] pixels(java.awt.image.BufferedImage picture) {
        return picture.getRGB(0, 0, picture.getWidth(), picture.getHeight(), null, 0, picture.getWidth());
    }

    private static JsonObject model(String name) throws IOException {
        return JsonParser.parseString(
                        Files.readString(Path.of("src/main/resources/Server/Models/MultiversalTale", name + ".json")))
                .getAsJsonObject();
    }

    private static List<JsonObject> parts(JsonObject asset) {
        List<JsonObject> parts = new java.util.ArrayList<>(List.of(asset));
        if (asset.has("DefaultAttachments")) {
            asset.getAsJsonArray("DefaultAttachments").forEach(part -> parts.add(part.getAsJsonObject()));
        }
        return parts;
    }

    /** The greys that show on a part. */
    private Set<Integer> greys(JsonObject part) throws IOException {
        var picture = javax.imageio.ImageIO.read(
                getClass().getResource("/Common/" + part.get("Texture").getAsString()));
        Set<Integer> greys = new java.util.TreeSet<>();
        for (int argb : pixels(picture)) {
            if ((argb >>> 24) != 0) {
                greys.add(argb & 255);
            }
        }
        return greys;
    }

    private static JsonObject json(java.util.zip.ZipFile assets, String entry) throws IOException {
        try (var in = new InputStreamReader(assets.getInputStream(assets.getEntry(entry)), StandardCharsets.UTF_8)) {
            var read = JsonParser.parseReader(in);
            if (read.isJsonObject()) {
                return read.getAsJsonObject();
            }
            JsonObject sets = new JsonObject();
            read.getAsJsonArray()
                    .forEach(set -> sets.add(
                            set.getAsJsonObject().get("Id").getAsString(),
                            set.getAsJsonObject().get("Gradients")));
            return sets;
        }
    }

    private static java.awt.image.BufferedImage ramp(java.util.zip.ZipFile assets, JsonObject sets, JsonObject part)
            throws IOException {
        String texture = sets.getAsJsonObject(part.get("GradientSet").getAsString())
                .getAsJsonObject(part.get("GradientId").getAsString())
                .get("Texture")
                .getAsString();
        try (var in = assets.getInputStream(assets.getEntry("Common/" + texture))) {
            return javax.imageio.ImageIO.read(in);
        }
    }

    /** Both styles are grey art, coloured while the game runs. */
    @Test
    void everyBodyHasAModelInBothStylesThatTakesAColour() throws Exception {
        var catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        List<String> ids = new java.util.ArrayList<>(Places.withoutOwners(() -> catalog).bodies().stream()
                .map(SkyBody::id)
                .filter(id -> !id.equals("multiversaltale:open_space"))
                .toList());
        ids.add("other:body");

        for (String id : ids) {
            for (boolean blocky : new boolean[] {false, true}) {
                String name = HytaleSkyModels.of(id, blocky);
                assertThat(name).startsWith(blocky ? "MT_Blocky_" : "MT_Body_");
                picture(name);
                for (JsonObject part : parts(model(name))) {
                    assertThat(part.has("GradientSet") && part.has("GradientId"))
                            .as(name)
                            .isTrue();
                    // Hytale fails the whole asset pack for an attached part outside these folders.
                    if (part.has("Model") && part.get("Model").getAsString().endsWith("Land.blockymodel")) {
                        assertThat(part.get("Model").getAsString()).startsWith("Resources/");
                        assertThat(part.get("Texture").getAsString()).startsWith("Resources/");
                        assertThat(getClass()
                                        .getResource(
                                                "/Common/" + part.get("Model").getAsString()))
                                .isNotNull();
                    }
                }
            }
        }
        assertThat(HytaleSkyModels.of("multiversaltale:lower_stars", true)).isEqualTo("MT_Body_Lower_Stars");
    }

    /** Every file name under the model folder follows Hytale's rule: uppercase the first letter and the first letter
     *  after each "_", so MT_Body_Uranus.json is fine but MT_Body_uranus.json is not. */
    @Test
    void everyModelFileNameFollowsHytalesRule() throws Exception {
        Path models = Path.of("src/main/resources/Server/Models/MultiversalTale");
        try (var files = Files.list(models)) {
            files.forEach(p -> {
                String file = p.getFileName().toString();
                assertThat(file).endsWith(".json");
                String stem = file.substring(0, file.length() - ".json".length());
                assertThat(HytaleSkyModels.toHytaleKey(stem)).as(file).isEqualTo(stem);
            });
        }
    }

    /** Each ball turns as its sheet says the body turns about its own axis, not as long as its day. */
    @Test
    void everyBallSpinsOnceInTheRotationPeriodOfItsSheet() throws Exception {
        int checked = 0;
        for (var sheet : PlaceFiles.shipped().entrySet()) {
            JsonObject facts = JsonParser.parseString(sheet.getValue()).getAsJsonObject();
            String name = facts.get("id").getAsString().substring("multiversaltale:".length());
            if (name.equals("open_space") || name.startsWith("other_")) { // another universe has no ball
                continue;
            }
            assertThat(facts.has("rotationPeriod")).as(name).isTrue();
            double days = facts.getAsJsonObject("rotationPeriod").get("value").getAsDouble();
            if (name.equals("sun")) {
                continue;
            }
            String file = "/Common/VFX/MultiversalTale/Bodies/" + name + ".blockyanim";
            try (var in = new InputStreamReader(getClass().getResourceAsStream(file), StandardCharsets.UTF_8)) {
                // 2,880 seconds of Hytale's day at 60 frames a second, in whole quarter turns.
                assertThat(JsonParser.parseReader(in)
                                .getAsJsonObject()
                                .get("duration")
                                .getAsLong())
                        .as(name)
                        .isEqualTo(4 * Math.round(days * 2_880 * 60 / 4));
                checked++;
            }
        }
        assertThat(checked).isEqualTo(22);
    }

    /** Open space is looked at by night, when a ball lit by the sky would be nearly black. */
    @Test
    void theBallOfAPlanetIsLitByItself() throws Exception {
        try (var in = new InputStreamReader(
                getClass().getResourceAsStream("/Common/VFX/MultiversalTale/Bodies/Ball.blockymodel"),
                StandardCharsets.UTF_8)) {
            assertThat(shading(JsonParser.parseReader(in))).isNotEmpty().containsOnly("fullbright");
        }
    }

    private static List<String> shading(com.google.gson.JsonElement part) {
        List<String> found = new java.util.ArrayList<>();
        if (part.isJsonArray()) {
            part.getAsJsonArray().forEach(child -> found.addAll(shading(child)));
        } else if (part.isJsonObject()) {
            part.getAsJsonObject().entrySet().forEach(entry -> {
                if (entry.getKey().equals("shadingMode")) {
                    found.add(entry.getValue().getAsString());
                } else {
                    found.addAll(shading(entry.getValue()));
                }
            });
        }
        return found;
    }

    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path folder;

    private void picture(String model) throws IOException {
        String file = "/Server/Models/MultiversalTale/" + model + ".json";
        assertThat(getClass().getResource(file)).as(file).isNotNull();
        try (var in = new InputStreamReader(getClass().getResourceAsStream(file), StandardCharsets.UTF_8)) {
            JsonObject asset = JsonParser.parseReader(in).getAsJsonObject();
            for (String key : List.of("Model", "Texture")) {
                String path = "/Common/" + asset.get(key).getAsString();
                assertThat(getClass().getResource(path)).as(path).isNotNull();
            }
            String spin = "/Common/"
                    + asset.getAsJsonObject("AnimationSets")
                            .getAsJsonObject("Spin")
                            .getAsJsonArray("Animations")
                            .get(0)
                            .getAsJsonObject()
                            .get("Animation")
                            .getAsString();
            assertThat(getClass().getResource(spin)).as(spin).isNotNull();
        }
    }
}
