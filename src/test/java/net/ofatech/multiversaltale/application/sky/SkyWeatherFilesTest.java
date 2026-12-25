package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SkyWeatherFilesTest {

    private static JsonObject weather(String id) throws IOException {
        String path = "/Server/Weathers/MultiversalTale/" + id + ".json";
        try (var file = SkyWeatherFilesTest.class.getResourceAsStream(path)) {
            assertThat(file).as(path).isNotNull();
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8))
                    .getAsJsonObject();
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
        var moons = weather("MT_Lunar_Eclipse").getAsJsonArray("Moons");

        assertThat(moons.size()).isEqualTo(5);
        for (var moon : moons) {
            assertThat(moon.getAsJsonObject().get("Texture").getAsString()).isEqualTo("Sky/MoonCycle/Moon_Full.png");
        }
    }

    @Test
    void theStreakOfAMeteorNamesOnlySpawnersWeShip() throws java.io.IOException {
        var folder = java.nio.file.Path.of("src/main/resources/Server/Particles/MultiversalTale");
        var system = com.google.gson.JsonParser.parseString(
                        java.nio.file.Files.readString(folder.resolve("MT_Meteor_Streak.particlesystem")))
                .getAsJsonObject();
        for (var spawner : system.getAsJsonArray("Spawners")) {
            String id = spawner.getAsJsonObject().get("SpawnerId").getAsString();
            assertThat(folder.resolve(id + ".particlespawner")).exists();
        }
    }
}
