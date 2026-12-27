package net.ofatech.multiversaltale.domain.model.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import org.junit.jupiter.api.Test;

class PlaceSheetTest {

    private static final Fact<Double> UNKNOWN = new Fact.Unknown<>("?");
    private static final Fact<Map<String, Double>> UNKNOWN_AIR = new Fact.Unknown<Map<String, Double>>("?");

    @Test
    void skyIsAbsentForAGroundPlaceWithoutTheField() {
        PlaceSheet ground = new PlaceSheet(
                "test:ground",
                "n",
                "terrain",
                "weather",
                UNKNOWN,
                UNKNOWN,
                UNKNOWN_AIR,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                UNKNOWN,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());

        assertThat(ground.sky()).isEmpty();
    }

    @Test
    void skyIsEternalDayForAFloatingPlaceWithoutTheField() {
        PlaceSheet floating = new PlaceSheet(
                "test:open_space",
                "n",
                "none",
                "weather",
                UNKNOWN,
                UNKNOWN,
                UNKNOWN_AIR,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                true,
                List.<Body>of(),
                Map.<String, String>of(),
                UNKNOWN,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());

        assertThat(floating.sky()).contains(FixedSky.DAY);
    }

    @Test
    void skyIsEternalNightForAFloatingPlaceWithTheField() {
        PlaceSheet floating = new PlaceSheet(
                "test:open_space",
                "n",
                "none",
                "weather",
                UNKNOWN,
                UNKNOWN,
                UNKNOWN_AIR,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                true,
                List.<Body>of(),
                Map.<String, String>of(),
                UNKNOWN,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(FixedSky.NIGHT));

        assertThat(floating.sky()).contains(FixedSky.NIGHT);
    }

    @Test
    void fieldDayWinsOverFloatingDefault() {
        PlaceSheet floating = new PlaceSheet(
                "test:open_space",
                "n",
                "none",
                "weather",
                UNKNOWN,
                UNKNOWN,
                UNKNOWN_AIR,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                true,
                List.<Body>of(),
                Map.<String, String>of(),
                UNKNOWN,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(FixedSky.DAY));

        assertThat(floating.sky()).contains(FixedSky.DAY);
    }

    @Test
    void nonFloatingPlaceWithFixedSkyDay() {
        PlaceSheet ground = new PlaceSheet(
                "test:ground",
                "n",
                "terrain",
                "weather",
                UNKNOWN,
                UNKNOWN,
                UNKNOWN_AIR,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                UNKNOWN,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(FixedSky.DAY));

        assertThat(ground.sky()).contains(FixedSky.DAY);
    }

    @Test
    void nonFloatingPlaceWithFixedSkyNight() {
        PlaceSheet ground = new PlaceSheet(
                "test:ground",
                "n",
                "terrain",
                "weather",
                UNKNOWN,
                UNKNOWN,
                UNKNOWN_AIR,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                UNKNOWN,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(FixedSky.NIGHT));

        assertThat(ground.sky()).contains(FixedSky.NIGHT);
    }
}
