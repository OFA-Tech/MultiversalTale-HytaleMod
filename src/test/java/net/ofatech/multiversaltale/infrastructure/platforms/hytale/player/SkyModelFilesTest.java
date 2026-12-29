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
    void theSunIsGreyArtThatTakesAColour() throws Exception {
        JsonObject sun;
        try (var in = new InputStreamReader(
                getClass().getResourceAsStream("/Server/Models/MultiversalTale/MT_Body_Sun.json"),
                StandardCharsets.UTF_8)) {
            sun = JsonParser.parseReader(in).getAsJsonObject();
        }
        assertThat(sun.get("GradientSet").getAsString()).isEqualTo("Colored_Cotton");
        assertThat(sun.get("GradientId").getAsString()).isEqualTo("White");
        var picture = javax.imageio.ImageIO.read(
                getClass().getResource("/Common/" + sun.get("Texture").getAsString()));
        for (int rgb : picture.getRGB(0, 0, picture.getWidth(), picture.getHeight(), null, 0, picture.getWidth())) {
            assertThat((rgb >> 16) & 255).isEqualTo((rgb >> 8) & 255).isEqualTo(rgb & 255);
        }
    }

    /** The blocky style has its own grey art for every body of ours, coloured while the game runs. */
    @Test
    void everyBodyHasAGreyCubeThatTakesAColour() throws Exception {
        var catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        List<String> ids = new java.util.ArrayList<>(Places.withoutOwners(() -> catalog).bodies().stream()
                .map(SkyBody::id)
                .filter(id -> !id.equals("multiversaltale:open_space"))
                .toList());
        ids.add("other:body");

        for (String id : ids) {
            String model = HytaleSkyModels.of(id, true);
            assertThat(model).startsWith("MT_Blocky_");
            picture(model);
            JsonObject asset;
            try (var in = new InputStreamReader(
                    getClass().getResourceAsStream("/Server/Models/MultiversalTale/" + model + ".json"),
                    StandardCharsets.UTF_8)) {
                asset = JsonParser.parseReader(in).getAsJsonObject();
            }
            assertThat(asset.get("GradientSet").getAsString()).as(model).isEqualTo("Colored_Cotton");
            assertThat(asset.has("GradientId")).as(model).isTrue();
            var picture = javax.imageio.ImageIO.read(
                    getClass().getResource("/Common/" + asset.get("Texture").getAsString()));
            for (int rgb : picture.getRGB(0, 0, picture.getWidth(), picture.getHeight(), null, 0, picture.getWidth())) {
                assertThat((rgb >> 16) & 255)
                        .as(model)
                        .isEqualTo((rgb >> 8) & 255)
                        .isEqualTo(rgb & 255);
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
