package net.ofatech.multiversaltale.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.Test;

class SkyModelFilesTest {

    /** A body we ship without a picture of its own would look like the grey ball of another mod's body. */
    @Test
    void everyPlanetAndMoonOfOursHasItsModelAndPicture() throws Exception {
        var catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new net.ofatech.multiversaltale.fakes.RecordingLog())
                .load();
        var places = net.ofatech.multiversaltale.application.place.Places.withoutOwners(() -> catalog);
        List<String> names = places.bodies().stream()
                .map(net.ofatech.multiversaltale.domain.model.sky.SkyBody::id)
                .filter(id -> id.startsWith("multiversaltale:")
                        && !id.equals("multiversaltale:sun")
                        && !id.equals("multiversaltale:open_space"))
                .map(id -> id.substring("multiversaltale:".length()))
                .toList();

        assertThat(names).contains("earth", "moon", "pluto");
        for (String name : names) {
            picture("MT_Body_" + name);
        }
        picture("MT_Body_Other");
    }

    /** Each ball turns as its sheet says the body turns about its own axis, not as long as its day. */
    @Test
    void everyBallSpinsOnceInTheRotationPeriodOfItsSheet() throws Exception {
        int checked = 0;
        for (var sheet : PlaceFiles.shipped().entrySet()) {
            JsonObject facts = JsonParser.parseString(sheet.getValue()).getAsJsonObject();
            String name = facts.get("id").getAsString().substring("multiversaltale:".length());
            if (name.equals("open_space")) {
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
        assertThat(checked).isEqualTo(21);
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
