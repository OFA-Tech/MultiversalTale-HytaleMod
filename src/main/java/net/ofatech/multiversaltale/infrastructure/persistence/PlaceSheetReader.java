package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;

/** Checks one place sheet. Every message starts with the field that is wrong. */
final class PlaceSheetReader {

    private static final Set<String> FIELDS = Set.of(
            "id",
            "name",
            "world",
            "gravity",
            "pressure",
            "air",
            "temperatureMin",
            "temperatureMax",
            "sunlight",
            "dayLength",
            "radiation",
            "sources");

    private final JsonObject sheet;
    private final Set<String> setByAdmin;
    private final Map<String, Fact.Source> sources = new HashMap<>();

    /** @param setByAdmin fields that may leave out their source */
    PlaceSheetReader(JsonObject sheet, Set<String> setByAdmin) {
        this.sheet = sheet;
        this.setByAdmin = setByAdmin;
    }

    /** @throws IllegalArgumentException if a field is wrong */
    PlaceSheet read() {
        onlyKeys(sheet, FIELDS, "");
        String id = text(sheet, "id", "id");
        check(id.matches("[a-z0-9_]+:[a-z0-9_]+"), "id must look like mod:place, in small letters");
        if (sheet.has("sources")) {
            JsonObject listed = object(sheet.get("sources"), "sources");
            listed.keySet().forEach(source -> sources.put(source, source(source, listed.get(source))));
        }
        JsonObject world = object(sheet.get("world"), "world");
        onlyKeys(world, Set.of("terrain", "weather"), "world.");
        Fact<Double> coldest = number("temperatureMin", "K", false);
        Fact<Double> hottest = number("temperatureMax", "K", false);
        if (coldest instanceof Fact.Known<Double> min && hottest instanceof Fact.Known<Double> max) {
            check(min.value() <= max.value(), "temperatureMin is above temperatureMax");
        }
        return new PlaceSheet(
                id,
                text(sheet, "name", "name"),
                text(world, "terrain", "world.terrain"),
                text(world, "weather", "world.weather"),
                number("gravity", "m/s2", true),
                number("pressure", "Pa", false),
                air(),
                coldest,
                hottest,
                number("sunlight", "W/m2", false),
                number("dayLength", "earth days", true),
                number("radiation", "mSv/day", false));
    }

    private Fact<Double> number(String field, String unit, boolean aboveZero) {
        Optional<Fact<Double>> unknown = unknown(field);
        if (unknown.isPresent()) {
            return unknown.get();
        }
        JsonObject fact = object(sheet.get(field), field);
        onlyKeys(fact, Set.of("value", "unit", "source", "note"), field + ".");
        double value = number(fact.get("value"), field);
        check(aboveZero ? value > 0 : value >= 0, field + " must be " + (aboveZero ? "above zero" : "zero or more"));
        check(text(fact, "unit", field + ".unit").equals(unit), field + " must be in " + unit);
        return new Fact.Known<>(value, note(fact, field), sourceOf(fact, field));
    }

    private Fact<Map<String, Double>> air() {
        Optional<Fact<Map<String, Double>>> unknown = unknown("air");
        if (unknown.isPresent()) {
            return unknown.get();
        }
        JsonObject fact = object(sheet.get("air"), "air");
        onlyKeys(fact, Set.of("shares", "source", "note"), "air.");
        JsonObject listed = object(fact.get("shares"), "air.shares");
        check(!listed.isEmpty(), "air.shares is empty; write it as unknown instead");
        Map<String, Double> shares = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> gas : listed.entrySet()) {
            double share = number(gas.getValue(), "air.shares." + gas.getKey());
            check(share >= 0, "air.shares." + gas.getKey() + " must be zero or more");
            shares.put(gas.getKey(), share);
        }
        double total = shares.values().stream().mapToDouble(Double::doubleValue).sum();
        // Published shares are rounded, so a full mix can add up to slightly more than 1.
        check(total <= 1.001, "air.shares add up to more than 1");
        return new Fact.Known<>(Map.copyOf(shares), note(fact, "air"), sourceOf(fact, "air"));
    }

    private <T> Optional<Fact<T>> unknown(String field) {
        if (!sheet.has(field)) {
            return Optional.of(new Fact.Unknown<>("Not given"));
        }
        JsonObject fact = object(sheet.get(field), field);
        if (!fact.has("unknown")) {
            return Optional.empty();
        }
        check(fact.size() == 1, field + " is marked unknown but also has other entries");
        return Optional.of(new Fact.Unknown<>(text(fact, "unknown", field + ".unknown")));
    }

    private Optional<Fact.Source> sourceOf(JsonObject fact, String field) {
        if (!fact.has("source") && setByAdmin.contains(field)) {
            return Optional.empty();
        }
        String id = text(fact, "source", field + ".source");
        check(sources.containsKey(id), field + " names the source \"" + id + "\", which is not in sources");
        return Optional.of(sources.get(id));
    }

    private static Fact.Source source(String id, JsonElement value) {
        String field = "sources." + id;
        JsonObject source = object(value, field);
        onlyKeys(source, Set.of("url", "checked"), field + ".");
        String url = text(source, "url", field + ".url");
        check(url.startsWith("https://"), field + ".url must start with https://");
        try {
            return new Fact.Source(id, url, LocalDate.parse(text(source, "checked", field + ".checked")));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(field + ".checked must be a date like 2026-12-24", e);
        }
    }

    private static String note(JsonObject fact, String field) {
        return fact.has("note") ? text(fact, "note", field + ".note") : "";
    }

    private static double number(JsonElement value, String field) {
        check(
                value != null
                        && value.isJsonPrimitive()
                        && value.getAsJsonPrimitive().isNumber(),
                field + " needs a number");
        double number = value.getAsDouble();
        check(Double.isFinite(number), field + " is too large");
        return number;
    }

    private static String text(JsonObject parent, String key, String field) {
        JsonElement value = parent.get(key);
        check(
                value != null
                        && value.isJsonPrimitive()
                        && value.getAsJsonPrimitive().isString()
                        && !value.getAsString().isBlank(),
                field + " needs a text");
        return value.getAsString();
    }

    static JsonObject object(JsonElement value, String field) {
        check(value != null && value.isJsonObject(), field + " must be a { } block");
        return value.getAsJsonObject();
    }

    private static void onlyKeys(JsonObject object, Set<String> allowed, String prefix) {
        for (String key : object.keySet()) {
            check(allowed.contains(key), prefix + key + " is not a known field");
        }
    }

    static void check(boolean right, String message) {
        if (!right) {
            throw new IllegalArgumentException(message);
        }
    }
}
