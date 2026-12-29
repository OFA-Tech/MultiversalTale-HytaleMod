package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;

/** A universe sheet's counterpart: what it copies from its source place, and what it says itself. */
final class Counterparts {

    /** What a sheet may say only with "universe": true. */
    static final Set<String> UNIVERSE_FIELDS = Set.of("universe", "sourceUniverse", "counterparts");

    /** Never IDs, names, places in the tree, orbits, other places, realm rules or fields of other mods. */
    private static final List<String> COPIED = List.of(
            "world",
            "gravity",
            "pressure",
            "air",
            "airDensity",
            "temperatureMin",
            "temperatureMax",
            "sunlight",
            "dayLength",
            "radiation",
            "planetWeather",
            "eternal",
            "seasons",
            "radius",
            "luminosity",
            "mass",
            "meanTemperature",
            "airMolarMass",
            "albedo",
            "emissivity",
            "axisTilt",
            "rotationPeriod",
            "sources");

    private static final Set<String> ENTRY_FIELDS =
            Set.of("of", "id", "name", "in", "world", "planetWeather", "eternal");

    private static final Set<String> WORLD_FIELDS = Set.of("terrain", "weather");

    private Counterparts() {}

    /** @throws IllegalArgumentException if the entry says something it may not, or leaves out what it must say */
    static JsonObject sheet(JsonObject source, JsonObject entry) {
        entry.keySet()
                .forEach(field -> PlaceSheetReader.check(
                        ENTRY_FIELDS.contains(field), field + " cannot be set for a counterpart"));
        for (String needed : List.of("of", "id", "name", "in")) {
            PlaceSheetReader.check(entry.has(needed), needed + " is missing");
        }
        JsonObject sheet = new JsonObject();
        for (String field : COPIED) {
            if (source.has(field)) {
                sheet.add(field, source.get(field).deepCopy());
            }
        }
        for (String field : List.of("id", "name", "in", "planetWeather", "eternal")) {
            if (entry.has(field)) {
                sheet.add(field, entry.get(field).deepCopy());
            }
        }
        if (entry.has("world")) {
            JsonObject world = sheet.has("world") ? sheet.getAsJsonObject("world") : new JsonObject();
            for (var part : PlaceSheetReader.object(entry.get("world"), "world").entrySet()) {
                PlaceSheetReader.check(
                        WORLD_FIELDS.contains(part.getKey()),
                        "world." + part.getKey() + " cannot be set for a counterpart");
                JsonElement value = part.getValue();
                world.add(part.getKey(), value.deepCopy());
            }
            sheet.add("world", world);
        }
        return sheet;
    }
}
