package net.ofatech.multiversaltale.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ShippedFilesTest {

    /** The build writes the manifest's dependencies from {@code manifest_dependencies}. */
    @Test
    void theModAsksForAtLeastTheControlCoreAndScienceCoreWeBuildAgainst() throws java.io.IOException {
        var versions = new java.util.Properties();
        try (var in = java.nio.file.Files.newInputStream(java.nio.file.Path.of("gradle.properties"))) {
            versions.load(in);
        }

        assertThat(versions.getProperty("manifest_dependencies").split(","))
                .contains(
                        "OFATech:ControlCore=>=" + versions.getProperty("controlcore_version"),
                        "OFATech:ScienceCore=>=" + versions.getProperty("sciencecore_version"));
    }

    /** A module we require must be named, so a server without it says why; one we can do without is optional. */
    @Test
    void theModNamesTheHytaleModulesItUses() throws java.io.IOException {
        var versions = new java.util.Properties();
        try (var in = java.nio.file.Files.newInputStream(java.nio.file.Path.of("gradle.properties"))) {
            versions.load(in);
        }

        assertThat(versions.getProperty("manifest_dependencies").split(","))
                .contains(
                        "Hytale:AssetModule=*",
                        "Hytale:EntityModule=*",
                        "Hytale:DamageModule=*",
                        "Hytale:PermissionsModule=*",
                        "Hytale:I18nModule=*")
                .doesNotContain("Hytale:VoiceModule=*", "Hytale:ServerPlayerListModule=*");
        assertThat(versions.getProperty("manifest_opt_dependencies").split(","))
                .contains("Hytale:VoiceModule=*", "Hytale:ServerPlayerListModule=*");
    }

    @ParameterizedTest
    @ValueSource(strings = {"es-ES", "pt-BR"})
    void everyLanguageTranslatesEveryText(String language) {
        Map<String, String> english = Lang.read("en-US");
        Map<String, String> translated = Lang.read(language);

        assertThat(translated).containsOnlyKeys(english.keySet());
        english.forEach((key, text) -> {
            // Some bodies are called the same in Spanish or Portuguese.
            if (!key.equals("multiversaltale.mod_name")
                    && !key.matches("multiversaltale\\.places\\.(deimos|venus|io|europa|titania|ceres)\\.name")) {
                assertThat(translated.get(key)).as(key).isNotBlank().isNotEqualTo(text);
            }
        });
    }

    /** ControlCore refuses every other command to a stranded player, and the /space page has no buttons. */
    @ParameterizedTest
    @ValueSource(strings = {"en-US", "es-ES", "pt-BR"})
    void theStrandedRefusalNamesEveryWayOut(String language) {
        assertThat(Lang.read(language).get("multiversaltale.space.held"))
                .contains("/space call", "/space return", "/space giveup")
                // ControlCore appends "You can use: /space" after a single space.
                .endsWith(".");
    }

    /** SOURCE-TERMS asks for NASA's name, and for the authors of the Mars radiation number. */
    @ParameterizedTest
    @ValueSource(strings = {"en-US", "es-ES", "pt-BR"})
    void thePlacesPageCreditsWhereTheNumbersComeFrom(String language) {
        assertThat(Lang.read(language).get("multiversaltale.places.credit"))
                .contains("NASA", "JPL", "Hassler", "Southwest Research Institute");
    }

    @Test
    void theStorePageCreditsThemToo() throws IOException {
        assertThat(Files.readString(Path.of("docs/curseforge.md")))
                .contains("NASA", "JPL", "Hassler", "Southwest Research Institute", "does not endorse");
    }

    @Test
    void everyDangerThatDoesDamageHasADeathMessage() {
        // Hytale's own drowning kills without air, and radiation only stops healing.
        assertThat(Lang.read("en-US"))
                .containsKeys(
                        Danger.PRESSURE.texts().death().orElseThrow(),
                        Danger.COLD.texts().death().orElseThrow(),
                        Danger.HEAT.texts().death().orElseThrow());
    }

    @Test
    void theSuitsDurabilityIsItsGasAndOnlyWeChangeIt() throws IOException {
        JsonObject suit = json("/Server/Item/Items/MultiversalTale/MT_Space_Suit.json");

        assertThat(suit.get("MaxDurability").getAsDouble()).isEqualTo(Suit.BASIC_GAS);
        assertThat(suit.get("DurabilityLossOnHit").getAsDouble()).isZero();
        assertThat(suit.get("DurabilityLossOnDeath").getAsBoolean()).isFalse();
        assertThat(suit.get("Repairable").getAsBoolean()).isFalse();
        assertThat(suit.getAsJsonObject("Recipe").getAsJsonArray("Output").toString())
                .contains("MT_Space_Suit", "MT_Thruster_Control");
    }

    @ParameterizedTest
    @ValueSource(strings = {"MT_Space_Suit", "MT_Thruster_Control", "MT_Air_Maker"})
    void ourItemsHaveTexts(String item) throws IOException {
        JsonObject texts =
                json("/Server/Item/Items/MultiversalTale/" + item + ".json").getAsJsonObject("TranslationProperties");

        assertThat(Lang.read("en-US"))
                .containsKeys(
                        texts.get("Name").getAsString(),
                        texts.get("Description").getAsString());
    }

    /** They are renewed every second, and must end alone if that ever stops. */
    @ParameterizedTest
    @CsvSource({"MT_Passed_Out, 2, 5", "MT_Frostbite, 2, 5", "MT_Tornado_Slow, 1.2, 2", "MT_Heat_Burn, 2, 5"})
    void ourEffectsEndByThemselves(String effect, double least, double most) throws IOException {
        JsonObject json = json("/Server/Entity/Effects/Status/" + effect + ".json");

        assertThat(json.has("Infinite")).isFalse();
        assertThat(json.get("Duration").getAsDouble()).isBetween(least, most);
    }

    /** The strengths the planet weather design gives: frostbite halves walking, a tornado leaves 85%. */
    @ParameterizedTest
    @CsvSource({"MT_Frostbite, 0.5", "MT_Tornado_Slow, 0.85"})
    void ourSlowsAreAsStrongAsDesigned(String effect, double speed) throws IOException {
        JsonObject json = json("/Server/Entity/Effects/Status/" + effect + ".json");

        assertThat(json.getAsJsonObject("ApplicationEffects")
                        .get("HorizontalSpeedMultiplier")
                        .getAsDouble())
                .isEqualTo(speed);
    }

    private JsonObject json(String file) throws IOException {
        try (var in = new InputStreamReader(getClass().getResourceAsStream(file), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    /** The heat takes the health, so the look must not take any of its own. */
    @Test
    void ourBurnIsOnlyALook() throws IOException {
        JsonObject burn = json("/Server/Entity/Effects/Status/MT_Heat_Burn.json");

        assertThat(burn.keySet())
                .containsExactlyInAnyOrder(
                        "ApplicationEffects", "OverlapBehavior", "Duration", "Debuff", "StatusEffectIcon");
    }

    @Test
    void whoPassedOutCannotAttackUseOrMove() throws IOException {
        JsonObject effects =
                json("/Server/Entity/Effects/Status/MT_Passed_Out.json").getAsJsonObject("ApplicationEffects");

        assertThat(effects.getAsJsonObject("MovementEffects").get("DisableAll").getAsBoolean())
                .isTrue();
        assertThat(effects.getAsJsonObject("AbilityEffects")
                        .getAsJsonArray("Disabled")
                        .toString())
                .contains("Primary", "Secondary", "Use", "Pick", "Dodge");
    }

    @Test
    void theOtherModsWeNeedAreNamedWithTheirLeastVersion() throws IOException {
        JsonObject needed = json("/manifest.json").getAsJsonObject("Dependencies");

        assertThat(needed.get("OFATech:ControlCore").getAsString()).isEqualTo(">=0.29.0");
        assertThat(needed.get("OFATech:ScienceCore").getAsString()).isEqualTo(">=0.4.0");
    }
}
