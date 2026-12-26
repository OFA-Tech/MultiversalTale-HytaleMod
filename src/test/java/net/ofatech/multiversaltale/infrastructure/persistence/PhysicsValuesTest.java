package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import org.junit.jupiter.api.Test;

class PhysicsValuesTest {

    @Test
    void theShippedValuesKeepTheirSourceAndGiveTheEscapeSpeed() throws IOException {
        SkyBody earth = shipped("earth");

        var mass = (Fact.Known<Double>) earth.physics().mass();
        assertThat(mass.value()).isEqualTo(5.9722e24);
        assertThat(mass.source().isPresent()).isTrue();
        // NASA's Earth fact sheet: 11.186 km/s.
        assertThat(earth.escapeSpeed().orElseThrow()).isCloseTo(11186, within(30.0));
        assertThat(shipped("mars").escapeSpeed().orElseThrow()).isCloseTo(5030, within(30.0));
        assertThat(shipped("mars").physics().airMolarMass()).isInstanceOf(Fact.Known.class);
        assertThat(shipped("io").physics().albedo()).isInstanceOf(Fact.Unknown.class);
        assertThat(shipped("earth").physics().emissivity()).isInstanceOf(Fact.Unknown.class);
    }

    @Test
    void aSheetWithoutTheValuesStillLoads() {
        SkyBody old = body("{\"id\": \"mod:rock\", \"name\": \"mod.rock\", \"place\": false}");

        assertThat(old.physics())
                .isEqualTo(new SkyBody.Physics(
                        old.physics().mass(),
                        old.physics().mass(),
                        old.physics().mass(),
                        old.physics().mass(),
                        old.physics().mass(),
                        old.physics().mass()));
        assertThat(old.physics().mass()).isInstanceOf(Fact.Unknown.class);
        assertThat(old.escapeSpeed()).isEmpty();
        assertThat(old.synchronousAltitude()).isEmpty();
    }

    @Test
    void theShippedValuesGiveTheOrbitSpeedAndTheSynchronousAltitude() throws IOException {
        SkyBody earth = shipped("earth");

        // NASA's Earth and Moon fact sheets: 29.78 and 1.022 km/s; a geostationary orbit is 35,786 km up.
        assertThat(earth.orbitSpeed(shipped("sun")).orElseThrow()).isCloseTo(29_780, within(100.0));
        assertThat(shipped("moon").orbitSpeed(earth).orElseThrow()).isCloseTo(1022, within(10.0));
        assertThat(earth.synchronousAltitude().orElseThrow()).isCloseTo(35_786_000, within(50_000.0));
    }

    @Test
    void anOrbitSpeedNeedsTheBodyItGoesAroundAndThatBodysMass() throws IOException {
        SkyBody earth = shipped("earth");
        SkyBody massless = body("{\"id\": \"%s\", \"name\": \"mod.rock\", \"place\": false}"
                .formatted(shipped("sun").id()));

        assertThat(shipped("moon").orbitSpeed(shipped("mars"))).isEmpty();
        assertThat(earth.orbitSpeed(massless)).isEmpty();
        assertThat(shipped("sun").orbitSpeed(earth)).isEmpty();
    }

    @Test
    void aShareAboveOneAndAnEmissivityOfNothingAreRefused() {
        String start = "{\"id\": \"mod:rock\", \"name\": \"mod.rock\", \"place\": false, "
                + "\"sources\": {\"a\": {\"url\": \"https://a.example\", \"checked\": \"2026-12-26\"}}, ";

        assertThatThrownBy(() -> body(start + "\"albedo\": {\"value\": 1.2, \"unit\": \"ratio\", \"source\": \"a\"}}"))
                .hasMessageStartingWith("albedo");
        assertThatThrownBy(
                        () -> body(start + "\"emissivity\": {\"value\": 0, \"unit\": \"ratio\", \"source\": \"a\"}}"))
                .hasMessageStartingWith("emissivity");
    }

    private static SkyBody shipped(String name) throws IOException {
        try (InputStream in = PhysicsValuesTest.class.getResourceAsStream("/sheets/" + name + ".json")) {
            return body(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static SkyBody body(String json) {
        JsonObject sheet = JsonParser.parseString(json).getAsJsonObject();
        return new PlaceSheetReader(sheet, Set.of()).body();
    }
}
