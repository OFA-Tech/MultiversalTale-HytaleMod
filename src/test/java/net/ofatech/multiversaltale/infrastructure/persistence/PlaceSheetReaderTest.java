package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Collections;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import org.junit.jupiter.api.Test;

class PlaceSheetReaderTest {

    private static final String BASE = """
            {
              "id": "test:place",
              "name": "places.place.name",
              "world": { "terrain": "Rock", "weather": "Rock_Sky" },
              "gravity": { "value": 1.62, "unit": "m/s2", "source": "book" },
              "air": { "shares": { "O2": 0.2, "N2": 0.8 }, "source": "book" },
              "temperatureMin": { "value": 95, "unit": "K", "source": "book" },
              "temperatureMax": { "value": 390, "unit": "K", "source": "book" },
              "pressure": { "unknown": "Nobody measured it" },
              "sources": { "book": { "url": "https://example.org/book", "checked": "2026-12-24" } }
            }
            """;

    private PlaceSheet read(String sheetJson) {
        JsonObject sheet = JsonParser.parseString(sheetJson).getAsJsonObject();
        return new PlaceSheetReader(sheet, Collections.emptySet()).place().orElseThrow();
    }

    private static String withEternal(String base, String value) {
        return base.substring(0, base.lastIndexOf('}')) + ", \"eternal\": \"" + value + "\" }";
    }

    @Test
    void absentEternalMeansNoFixedSky() {
        PlaceSheet sheet = read(BASE);

        assertThat(sheet.sky()).isEmpty();
    }

    @Test
    void eternalDayReadsFixedSkyDay() {
        PlaceSheet sheet = read(withEternal(BASE, "day"));

        assertThat(sheet.sky()).contains(FixedSky.DAY);
    }

    @Test
    void eternalNightReadsFixedSkyNight() {
        PlaceSheet sheet = read(withEternal(BASE, "night"));

        assertThat(sheet.sky()).contains(FixedSky.NIGHT);
    }

    @Test
    void wrongEternalValueIsRefused() {
        assertThatThrownBy(() -> read(withEternal(BASE, "dawn")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("eternal");
    }

    @Test
    void numberEternalValueIsRefused() {
        String withNumber = BASE.substring(0, BASE.lastIndexOf('}')) + ", \"eternal\": 0.5 }";
        assertThatThrownBy(() -> read(withNumber))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("eternal");
    }
}
