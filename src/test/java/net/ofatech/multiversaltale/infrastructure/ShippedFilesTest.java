package net.ofatech.multiversaltale.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ShippedFilesTest {

    @ParameterizedTest
    @ValueSource(strings = {"es-ES", "pt-BR"})
    void everyLanguageTranslatesEveryText(String language) {
        Map<String, String> english = Lang.read("en-US");
        Map<String, String> translated = Lang.read(language);

        assertThat(translated).containsOnlyKeys(english.keySet());
        english.forEach((key, text) -> {
            if (!key.equals("multiversaltale.mod_name")) {
                assertThat(translated.get(key)).as(key).isNotBlank().isNotEqualTo(text);
            }
        });
    }

    @Test
    void everyDangerThatDoesDamageHasADeathMessage() {
        // Hytale's own drowning kills without air, and radiation only stops healing.
        assertThat(Lang.read("en-US"))
                .containsKeys(
                        "multiversaltale.death." + Danger.PRESSURE.name().toLowerCase(),
                        "multiversaltale.death." + Danger.COLD.name().toLowerCase(),
                        "multiversaltale.death." + Danger.HEAT.name().toLowerCase());
    }

    /** They are renewed every second, and must end alone if that ever stops. */
    @ParameterizedTest
    @ValueSource(strings = {"MT_Passed_Out", "MT_Frostbite"})
    void ourEffectsEndByThemselves(String effect) throws IOException {
        String file = "/Server/Entity/Effects/Status/" + effect + ".json";
        JsonObject json;
        try (var in = new InputStreamReader(getClass().getResourceAsStream(file), StandardCharsets.UTF_8)) {
            json = JsonParser.parseReader(in).getAsJsonObject();
        }

        assertThat(json.has("Infinite")).isFalse();
        assertThat(json.get("Duration").getAsDouble()).isBetween(2.0, 5.0);
    }
}
