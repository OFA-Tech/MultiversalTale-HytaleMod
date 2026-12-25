package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.Test;

class WeatherRankTest {

    private final PlaceSheet air = TestPlaces.all().all().stream()
            .filter(place -> place.id().equals("test:green"))
            .findFirst()
            .orElseThrow();

    @Test
    void theRarerAndRougherWeatherWins() {
        assertThat(rank(PlanetWeather.TORNADO)).isEqualTo(50);
        assertThat(rank(PlanetWeather.METEORS)).isEqualTo(40);
        assertThat(rank(PlanetWeather.DUST_STORM)).isEqualTo(20);
        assertThat(rank(PlanetWeather.STORM)).isEqualTo(10);
        assertThat(rank(PlanetWeather.AURORA)).isEqualTo(5);
    }

    private int rank(String kind) {
        return new PlanetWeather(kind, 5, 10, 1, Optional.empty())
                .event(air)
                .orElseThrow()
                .rank();
    }
}
