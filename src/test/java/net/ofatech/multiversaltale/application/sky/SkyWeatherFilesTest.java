package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SkyWeatherFilesTest {

    private static JsonObject weather(String id) throws IOException {
        return json("/Server/Weathers/MultiversalTale/" + id + ".json");
    }

    private static JsonObject json(String path) throws IOException {
        try (var file = SkyWeatherFilesTest.class.getResourceAsStream(path)) {
            assertThat(file).as(path).isNotNull();
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "MT_Solar_Eclipse",
                "MT_Lunar_Eclipse",
                "MT_Lunar_Eclipse_Partial",
                "MT_Moon_Eclipse",
                "MT_Moon_Eclipse_Partial"
            })
    void everyEclipseHasItsWeather(String id) throws IOException {
        assertThat(weather(id).keySet()).contains("Stars", "Moons", "SkyTopColors", "SunColors", "MoonColors");
    }

    @ParameterizedTest
    @CsvSource({"moon, MT_Moon_Sky"})
    void thePlacesWithoutAirHaveABlackSkyWithStars(String sheet, String id) throws IOException {
        var world = json("/sheets/" + sheet + ".json").getAsJsonObject("world");

        assertThat(world.get("weather").getAsString()).isEqualTo(id);
        assertThat(weather(id).keySet()).contains("Stars");
        for (var color : weather(id).getAsJsonArray("SkyTopColors")) {
            assertThat(color.getAsJsonObject().get("Color").getAsString()).isEqualTo("#000000ff");
        }
    }

    /** A solid top hides the stars, and our Sun is drawn as a body, so Hytale's must not be a second one. */
    @Test
    void openSpaceShowsItsStarsAndNoSkySun() throws IOException {
        var sky = weather("MT_Open_Space_Sky");

        assertThat(color(sky, "SkyTopColors")).isEqualTo("#00000000");
        assertThat(color(sky, "SunGlowColors")).isEqualTo("#00000000");
        assertThat(sky.getAsJsonArray("SunScales")
                        .get(0)
                        .getAsJsonObject()
                        .get("Value")
                        .getAsDouble())
                .isZero();
    }

    private static String color(JsonObject sky, String field) {
        return sky.getAsJsonArray(field).get(0).getAsJsonObject().get("Color").getAsString();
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
    void theMarsDustStormIsRedBlowsSandAndHidesWhatIsFartherThanNinetySixBlocks() throws IOException {
        JsonObject storm = weather("MT_Mars_Dust_Storm");

        assertThat(storm.getAsJsonArray("FogDistance").get(1).getAsInt()).isEqualTo(96);
        assertThat(storm.getAsJsonObject("Particle").get("SystemId").getAsString())
                .isEqualTo("Sand_Storm");
        assertThat(storm.getAsJsonObject("Particle").get("OvergroundOnly").getAsBoolean())
                .isTrue();
        assertThat(storm.get("ScreenEffect").getAsString()).isEqualTo("ScreenEffects/Sand.png");
        for (String colours : new String[] {"SkyTopColors", "FogColors"}) {
            for (var element : storm.getAsJsonArray(colours)) {
                String rgb = element.getAsJsonObject().get("Color").getAsString();
                int red = Integer.parseInt(rgb.substring(1, 3), 16);
                int green = Integer.parseInt(rgb.substring(3, 5), 16);
                int blue = Integer.parseInt(rgb.substring(5, 7), 16);
                assertThat(red > green && green >= blue).as(colours + " " + rgb).isTrue();
            }
        }
    }

    @Test
    void anAuroraTurnsTheNightSkyGreenAndLeavesNoonAlone() throws IOException {
        for (var element : weather("MT_Aurora").getAsJsonArray("SkyTopColors")) {
            var color = element.getAsJsonObject();
            int hour = color.get("Hour").getAsInt();
            String rgb = color.get("Color").getAsString();
            int red = Integer.parseInt(rgb.substring(1, 3), 16);
            int green = Integer.parseInt(rgb.substring(3, 5), 16);
            int blue = Integer.parseInt(rgb.substring(5, 7), 16);

            assertThat(green > red && green > blue).as("hour " + hour).isEqualTo(hour < 5 || hour > 19);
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
