package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.bson.BsonDocument;
import org.bson.BsonValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SkyWeatherFilesTest {

    private static BsonDocument weather(String id) throws IOException {
        String path = "/Server/Weathers/MultiversalTale/" + id + ".json";
        try (var file = SkyWeatherFilesTest.class.getResourceAsStream(path)) {
            assertThat(file).as(path).isNotNull();
            return BsonDocument.parse(new String(file.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"MT_Solar_Eclipse", "MT_Lunar_Eclipse", "MT_Moon_Eclipse"})
    void everyEclipseHasItsWeather(String id) throws IOException {
        assertThat(weather(id).keySet()).contains("Stars", "Moons", "SkyTopColors", "SunColors", "MoonColors");
    }

    /** Hytale picks the picture by the night, so only five of the same give a full moon in any night. */
    @Test
    void theRedMoonIsFullInEveryNight() throws IOException {
        var moons = weather("MT_Lunar_Eclipse").getArray("Moons");

        assertThat(moons).hasSize(5);
        assertThat(moons.stream()
                        .map(BsonValue::asDocument)
                        .map(moon -> moon.getString("Texture").getValue()))
                .containsOnly("Sky/MoonCycle/Moon_Full.png");
    }
}
