package net.ofatech.multiversaltale.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.ofatech.sciencecore.domain.science.Constants;
import net.ofatech.sciencecore.domain.science.Unit;
import org.junit.jupiter.api.Test;

/** The same numbers as ScienceCore's constants, written twice in the sheets: they must not drift apart. */
class ScienceCoreSheetsTest {

    private static JsonObject sheet(String id) throws IOException {
        try (var in = new InputStreamReader(
                ScienceCoreSheetsTest.class.getResourceAsStream("/sheets/" + id + ".json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    private static double value(JsonObject fact) {
        return fact.get("value").getAsDouble();
    }

    @Test
    void sunMassAndLuminosityMatchConstants() throws IOException {
        JsonObject sun = sheet("sun");
        assertThat(value(sun.getAsJsonObject("mass"))).as("sun mass kg").isEqualTo(Constants.SUN_MASS);
        assertThat(value(sun.getAsJsonObject("luminosity")))
                .as("sun luminosity W")
                .isEqualTo(Constants.SUN_POWER);
    }

    @Test
    void moonDistanceAndDayLengthMatchConstants() throws IOException {
        JsonObject moon = sheet("moon");
        double distanceKm = value(moon.getAsJsonObject("orbit").getAsJsonObject("distance"));
        assertThat(distanceKm).as("moon distance km").isEqualTo(Unit.METRE.to(Unit.KILOMETRE, Constants.MOON_DISTANCE));
        double dayLengthDays = value(moon.getAsJsonObject("dayLength"));
        assertThat(dayLengthDays).as("moon day length days").isEqualTo(Constants.MOON_MONTH / 86_400);
    }

    @Test
    void earthPeriodMatchesConstants() throws IOException {
        JsonObject earth = sheet("earth");
        double periodDays = value(earth.getAsJsonObject("orbit").getAsJsonObject("period"));
        assertThat(periodDays).as("earth period days").isEqualTo(Constants.EARTH_ORBIT_TIME / 86_400);
    }

    @Test
    void sunlightMatchesConstants() throws IOException {
        double moonSunlight = value(sheet("moon").getAsJsonObject("sunlight"));
        double openSpaceSunlight = value(sheet("open_space").getAsJsonObject("sunlight"));
        assertThat(moonSunlight).as("moon sunlight W/m2").isEqualTo(Constants.SUNLIGHT_AT_EARTH);
        assertThat(openSpaceSunlight).as("open space sunlight W/m2").isEqualTo(Constants.SUNLIGHT_AT_EARTH);
    }
}
