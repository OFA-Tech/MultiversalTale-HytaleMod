package net.ofatech.multiversaltale.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The shipped numbers, blocks, colours and recipes, so that none changes without somebody meaning it. */
class ShippedValuesTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "moon   | gravity=1.62 pressure=3.0E-10 air=? temperatureMin=95 temperatureMax=390 sunlight=1361 dayLength=29.53 radiation=?",
                "mars   | gravity=3.73 pressure=636 temperatureMin=184 temperatureMax=242 sunlight=586.2 dayLength=1.0275 radiation=0.67 airDensity=0.016",
                "titan  | gravity=1.35 pressure=162000 temperatureMin=94 temperatureMax=94 sunlight=14.82 dayLength=15.945448 radiation=?",
                "europa | gravity=1.31 pressure=0 air=? temperatureMin=50 temperatureMax=140 sunlight=50.26 dayLength=3.525463 radiation=?",
                "mercury| gravity=3.7 pressure=5.0E-10 air=? temperatureMin=93 temperatureMax=703 sunlight=9082.7 dayLength=175.94 radiation=?",
                "io     | gravity=1.8 pressure=0 air=? temperatureMin=90 temperatureMax=? sunlight=50.26 dayLength=1.762732 radiation=?"
            })
    void aSheetHasItsNumbersAndSaysWhatIsUnknown(String sheet, String expected) throws IOException {
        JsonObject json = json("/sheets/" + sheet + ".json");

        for (String pair : expected.split(" ")) {
            String[] field = pair.split("=");
            JsonObject fact = json.getAsJsonObject(field[0]);
            if (field[1].equals("?")) {
                assertThat(fact.keySet()).as(field[0]).containsExactly("unknown");
            } else {
                assertThat(fact.get("value").getAsDouble()).as(field[0]).isEqualTo(Double.parseDouble(field[1]));
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"mars, CO2 0.951 N2 0.0259 Ar 0.0194 O2 0.0016 CO 6.0E-4", "titan, N2 0.95 CH4 0.05"})
    void aKnownMixHasItsShares(String sheet, String shares) throws IOException {
        JsonObject air = json("/sheets/" + sheet + ".json").getAsJsonObject("air");

        assertThat(air.getAsJsonObject("shares").entrySet().stream()
                        .map(share -> share.getKey() + " " + share.getValue().getAsDouble())
                        .collect(Collectors.joining(" ")))
                .isEqualTo(shares);
    }

    /** From the bedrock up: every block and fluid as the biome lays them, and the tint. */
    @ParameterizedTest
    @CsvSource({
        "MT_Moon, Rock_Bedrock Rock_Basalt Rock_Stone Empty, #808080",
        "MT_Mars, Rock_Bedrock Soil_Gravel_Sand_Red Rock_Sandstone_Red Rock_Stone Empty, #b5643c",
        "MT_Titan, Rock_Bedrock Soil_Sand_Ashen Rock_Sandstone Empty, #9a6a2f",
        "MT_Ice, Rock_Bedrock Rock_Ice Rock_Ice_Permafrost Empty, #c8dcef",
        "MT_Io, Rock_Bedrock Soil_Ash Rock_Volcanic Lava_Source Empty, #c9b23c"
    })
    void theGroundOfAPlaceIsMadeOfItsBlocks(String name, String blocks, String tint) throws IOException {
        JsonObject biome = json("/Server/HytaleGenerator/Biomes/" + name + ".json");
        List<String> found = new ArrayList<>();
        materials(biome.get("MaterialProvider"), found);

        assertThat(String.join(" ", found)).isEqualTo(blocks);
        assertThat(biome.getAsJsonObject("TintProvider").get("Color").getAsString())
                .isEqualTo(tint);
    }

    /** At noon. A moon colour without opacity draws no Moon. */
    @ParameterizedTest
    @CsvSource({
        "MT_Moon_Sky, #000000ff, #ffffff, 1.0",
        "MT_Open_Space_Sky, #00000000, #00000000, 0.0",
        "MT_Mars_Sky, #b98a5cff, #fff1dc, 0.66",
        "MT_Titan_Sky, #b8782cff, #e0a050, 0.66"
    })
    void theSkyOfAPlaceHasItsColoursSunAndNoMoon(String sky, String top, String sun, double width) throws IOException {
        JsonObject json = json("/Server/Weathers/MultiversalTale/" + sky + ".json");

        assertThat(atNoon(json, "SkyTopColors").get("Color").getAsString()).isEqualTo(top);
        assertThat(atNoon(json, "SunColors").get("Color").getAsString()).isEqualTo(sun);
        assertThat(atNoon(json, "SunScales").get("Value").getAsDouble()).isEqualTo(width);
        assertThat(atNoon(json, "MoonColors").get("Color").getAsString()).isEqualTo("#00000000");
        assertThat(json.get("Stars").getAsString()).isEqualTo("Sky/Stars.png");
    }

    /** A guess not proven in game: the moon colour lights the ground at night. No size draws no Moon in the sky. */
    @Test
    void theOtherMarsHasMoonlightOnTheGroundUnderABlackStarrySky() throws IOException {
        JsonObject json = json("/Server/Weathers/MultiversalTale/MT_Other_Mars_Sky.json");

        assertThat(json("/sheets/other_universe.json")
                        .getAsJsonArray("counterparts")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonObject("world")
                        .get("weather")
                        .getAsString())
                .isEqualTo("MT_Other_Mars_Sky");
        assertThat(atMidnight(json, "MoonColors").get("Color").getAsString()).isEqualTo("#98aff2ff");
        assertThat(atMidnight(json, "MoonScales").get("Value").getAsDouble()).isZero();
        assertThat(atMidnight(json, "SkyTopColors").get("Color").getAsString()).isEqualTo("#05040aff");
        assertThat(json.get("Stars").getAsString()).isEqualTo("Sky/Stars.png");
    }

    private static JsonObject atMidnight(JsonObject weather, String list) {
        return weather.getAsJsonArray(list).asList().stream()
                .map(JsonElement::getAsJsonObject)
                .filter(each -> each.get("Hour").getAsInt() == 0)
                .findFirst()
                .orElseThrow();
    }

    @ParameterizedTest
    @CsvSource({
        "MT_Space_Suit, 10 Ingredient_Bar_Iron 8 Ingredient_Leather_Light 10 Ingredient_Fabric_Scrap_Linen",
        "MT_Air_Maker, 12 Ingredient_Bar_Iron 8 Ingredient_Bar_Copper",
        "MT_Thruster_Control, 2 Ingredient_Bar_Iron 1 Ingredient_Leather_Light"
    })
    void anItemIsCraftedFromItsInputs(String item, String inputs) throws IOException {
        JsonArray input = json("/Server/Item/Items/MultiversalTale/" + item + ".json")
                .getAsJsonObject("Recipe")
                .getAsJsonArray("Input");

        assertThat(input.asList().stream()
                        .map(JsonElement::getAsJsonObject)
                        .map(each -> each.get("Quantity").getAsInt() + " "
                                + each.get("ItemId").getAsString())
                        .collect(Collectors.joining(" ")))
                .isEqualTo(inputs);
    }

    private static void materials(JsonElement node, List<String> found) {
        if (node.isJsonArray()) {
            node.getAsJsonArray().forEach(each -> materials(each, found));
        } else if (node.isJsonObject()) {
            node.getAsJsonObject().entrySet().forEach(entry -> {
                if (entry.getKey().equals("Solid") || entry.getKey().equals("Fluid")) {
                    if (entry.getValue().isJsonPrimitive()) {
                        found.add(entry.getValue().getAsString());
                        return;
                    }
                }
                materials(entry.getValue(), found);
            });
        }
    }

    /** The last entry that starts before noon. */
    private static JsonObject atNoon(JsonObject sky, String list) {
        return sky.getAsJsonArray(list).asList().stream()
                .map(JsonElement::getAsJsonObject)
                .filter(entry -> entry.get("Hour").getAsDouble() <= 12)
                .reduce((first, second) -> second)
                .orElseThrow();
    }

    private static JsonObject json(String path) throws IOException {
        try (var in =
                new InputStreamReader(ShippedValuesTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }
}
