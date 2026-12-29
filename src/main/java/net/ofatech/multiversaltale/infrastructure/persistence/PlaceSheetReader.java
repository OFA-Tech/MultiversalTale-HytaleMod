package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;

/** Checks one place sheet. Every message starts with the field that is wrong. Fields we do not know are kept. */
final class PlaceSheetReader {

    private static final String ID = "[a-z0-9_]+:[a-z0-9_]+";

    static final Set<String> FIELDS = Set.of(
            "id",
            "name",
            "in",
            "world",
            "gravity",
            "pressure",
            "air",
            "temperatureMin",
            "temperatureMax",
            "sunlight",
            "dayLength",
            "radiation",
            "airDensity",
            "floating",
            "starlight",
            "bodies",
            "planetWeather",
            "place",
            "radius",
            "luminosity",
            "mass",
            "meanTemperature",
            "airMolarMass",
            "albedo",
            "emissivity",
            "axisTilt",
            "rotationPeriod",
            "orbit",
            "seasons",
            "sources",
            "eternal",
            "realm",
            "universe",
            "sourceUniverse",
            "counterparts");

    /** All that a realm, a layer of another world, may have. */
    private static final Set<String> REALM_SHEET_FIELDS = Set.of("id", "name", "in", "place", "sources", "realm");

    /** The server cannot keep these apart, or nobody has seen it do so. */
    private static final List<String> NOT_SEPARATED = List.of(
            "sounds",
            "particles",
            "systemMessages",
            "collision",
            "creatureNotice",
            "walkOverPickup",
            "creaturesAndItems",
            "weather",
            "time");

    /** All that a file without a place may have. */
    private static final Set<String> SKY_FIELDS = Set.of(
            "id",
            "name",
            "in",
            "place",
            "radius",
            "luminosity",
            "mass",
            "meanTemperature",
            "airMolarMass",
            "albedo",
            "emissivity",
            "axisTilt",
            "rotationPeriod",
            "orbit",
            "seasons",
            "sources",
            "gravity",
            "pressure",
            "temperatureMin",
            "temperatureMax",
            "dayLength",
            "realm",
            "universe",
            "sourceUniverse",
            "counterparts");

    /** What the main world may say about itself, although it is not one of the places. */
    private static final Set<String> MAIN_FIELDS = Set.of(
            "gravity",
            "pressure",
            "air",
            "airDensity",
            "temperatureMin",
            "temperatureMax",
            "sunlight",
            "dayLength",
            "radiation");

    static final Set<String> ORBIT_FIELDS =
            Set.of("around", "distance", "period", "tilt", "facesParent", "eccentricity", "closestPoint");

    private final JsonObject sheet;
    private final Set<String> setByAdmin;
    private final Map<String, Fact.Source> sources = new HashMap<>();
    private final Map<String, String> extras = new LinkedHashMap<>();

    /**
     * @param setByAdmin fields that may leave out their source
     * @throws IllegalArgumentException if a source is wrong
     */
    PlaceSheetReader(JsonObject sheet, Set<String> setByAdmin) {
        this.sheet = sheet;
        this.setByAdmin = setByAdmin;
        if (sheet.has("sources")) {
            JsonObject listed = object(sheet.get("sources"), "sources");
            listed.keySet().forEach(source -> sources.put(source, source(source, listed.get(source))));
        }
    }

    /**
     * @return the place, or empty for a body that nobody can go to
     * @throws IllegalArgumentException if a field is wrong
     */
    Optional<PlaceSheet> place() {
        keepUnknown(sheet, FIELDS, "");
        boolean isPlace = flag(sheet, "place", "place", true);
        checkUniverse(isPlace);
        if (sheet.has("realm")) {
            if (isPlace) {
                check(sheet.has("world"), "realm needs \"place\": false or a world");
            } else {
                sheet.keySet()
                        .forEach(field -> check(
                                REALM_SHEET_FIELDS.contains(field) || !FIELDS.contains(field),
                                field + " does not belong in a file with \"realm\""));
            }
        }
        if (!isPlace) {
            sheet.keySet()
                    .forEach(field -> check(
                            SKY_FIELDS.contains(field)
                                    || !FIELDS.contains(field)
                                    || isMain() && MAIN_FIELDS.contains(field),
                            field + " does not belong in a file with \"place\": false"));
            return Optional.empty();
        }
        return Optional.of(readPlace());
    }

    private void checkUniverse(boolean isPlace) {
        boolean universe = flag(sheet, "universe", "universe", false);
        check(
                universe || Counterparts.UNIVERSE_FIELDS.stream().noneMatch(sheet::has),
                "sourceUniverse and counterparts need \"universe\": true");
        check(!universe || !isPlace, "a universe needs \"place\": false");
        JsonElement list = sheet.get("counterparts");
        check(
                list == null
                        || list.isJsonArray()
                                && list.getAsJsonArray().asList().stream().allMatch(JsonElement::isJsonObject),
                "counterparts must be a list of objects");
    }

    /** The values of the main world; empty in every other file. */
    Optional<PlaceSheet> main() {
        return !flag(sheet, "place", "place", true) && isMain() ? Optional.of(sheet(id(), "", "")) : Optional.empty();
    }

    /** @throws IllegalArgumentException if a field is wrong */
    Optional<Realm> realm() {
        if (!sheet.has("realm") || flag(sheet, "place", "place", true)) {
            return Optional.empty();
        }
        JsonObject rules = object(sheet.get("realm"), "realm");
        Set<String> known = new HashSet<>(NOT_SEPARATED);
        known.add("playersMayEnter");
        known.add("useBlocks");
        known.add("stayOnDeath");
        known.add("watchers");
        // "death" is only for realms with their own land; a layer refuses it.
        check(!rules.has("death"), "realm.death is only for realms with their own land");
        Map<Realm.Channel, Realm.Crossing> channels = new EnumMap<>(Realm.Channel.class);
        for (Realm.Channel channel : Realm.Channel.values()) {
            known.add(channel.field());
            if (rules.has(channel.field())) {
                channels.put(channel, crossing(rules, channel.field()));
            }
        }
        for (String field : NOT_SEPARATED) {
            check(
                    !rules.has(field) || crossing(rules, field) == Realm.Crossing.BOTH,
                    "realm." + field + " is not separated until seen in game, so it can only be both");
        }
        keepUnknown(rules, known, "realm.");
        return Optional.of(new Realm(
                id(),
                text(sheet, "name", "name"),
                idIn(sheet, "in", "in"),
                channels,
                flag(rules, "playersMayEnter", "realm.playersMayEnter", false),
                flag(rules, "useBlocks", "realm.useBlocks", false),
                flag(rules, "stayOnDeath", "realm.stayOnDeath", false),
                watchers(rules)));
    }

    private static Set<PlayerId> watchers(JsonObject rules) {
        Set<PlayerId> watchers = new HashSet<>();
        if (rules.has("watchers")) {
            String wrong = "realm.watchers must be a list of player UUIDs";
            check(rules.get("watchers").isJsonArray(), wrong);
            for (JsonElement each : rules.get("watchers").getAsJsonArray()) {
                check(each.isJsonPrimitive() && each.getAsString().matches(UUID_FORM), wrong);
                watchers.add(PlayerId.of(UUID.fromString(each.getAsString())));
            }
        }
        return watchers;
    }

    private static final String UUID_FORM =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private static Realm.Crossing crossing(JsonObject rules, String key) {
        String said = text(rules, key, "realm." + key);
        for (Realm.Crossing crossing : Realm.Crossing.values()) {
            if (crossing.name().toLowerCase(Locale.ROOT).equals(said)) {
                return crossing;
            }
        }
        throw new IllegalArgumentException("realm." + key + " must be both, in, out or none");
    }

    private boolean isMain() {
        return SkyEvent.MAIN_WORLD.equals(id());
    }

    /** Fields we do not know, as JSON text. Complete once both the place and the body were read. */
    Map<String, String> extras() {
        return Collections.unmodifiableMap(extras);
    }

    /** @throws IllegalArgumentException if a field is wrong */
    SkyBody body() {
        String id = id();
        Fact<Double> tilt = number(sheet, "axisTilt", "axisTilt", "degrees", false);
        check(!(tilt instanceof Fact.Known<Double> known) || known.value() <= 180, "axisTilt must be 180 or less");
        Fact<Double> rotation = number(sheet, "rotationPeriod", "rotationPeriod", "earth days", true);
        return new SkyBody(
                id,
                text(sheet, "name", "name"),
                number(sheet, "radius", "radius", "km", true),
                tilt,
                sheet.has("orbit") ? Optional.of(orbit(object(sheet.get("orbit"), "orbit"))) : Optional.empty(),
                sheet.has("seasons") ? Optional.of(idIn(sheet, "seasons", "seasons")) : Optional.empty(),
                extras(),
                new SkyBody.Surface(
                        number("gravity", "m/s2", true),
                        number("pressure", "Pa", false),
                        number("temperatureMin", "K", false),
                        number("temperatureMax", "K", false),
                        number("dayLength", "earth days", true)),
                sheet.has("in") ? Optional.of(idIn(sheet, "in", "in")) : Optional.empty(),
                sheet.has("luminosity") ? Optional.of(number("luminosity", "W", true)) : Optional.empty(),
                new SkyBody.Physics(
                        number("mass", "kg", true),
                        number("meanTemperature", "K", false),
                        number("airMolarMass", "g/mol", true),
                        share("albedo", false),
                        share("emissivity", true),
                        rotation));
    }

    private Fact<Double> share(String field, boolean aboveZero) {
        Fact<Double> share = number(field, "ratio", aboveZero);
        check(!(share instanceof Fact.Known<Double> known) || known.value() <= 1, field + " must be 1 or less");
        return share;
    }

    private Orbit orbit(JsonObject orbit) {
        keepUnknown(orbit, ORBIT_FIELDS, "orbit.");
        Fact<Double> eccentricity = number(orbit, "eccentricity", "orbit.eccentricity", "ratio", false);
        check(
                !(eccentricity instanceof Fact.Known<Double> oval) || oval.value() >= 0 && oval.value() < 0.9,
                "orbit.eccentricity must be 0 or more and less than 0.9");
        return new Orbit(
                idIn(orbit, "around", "orbit.around"),
                number(orbit, "distance", "orbit.distance", "km", true),
                number(orbit, "period", "orbit.period", "earth days", true),
                number(orbit, "tilt", "orbit.tilt", "degrees", false),
                flag(orbit, "facesParent", "orbit.facesParent", false),
                eccentricity,
                number(orbit, "closestPoint", "orbit.closestPoint", "degrees", false));
    }

    private String id() {
        return idIn(sheet, "id", "id");
    }

    static String idIn(JsonObject parent, String key, String field) {
        String id = text(parent, key, field);
        check(id.matches(ID), field + " must look like mod:name, in small letters");
        check(id.length() <= 64, field + " must have at most 64 characters");
        return id;
    }

    private PlaceSheet readPlace() {
        String id = id();
        JsonObject world = object(sheet.get("world"), "world");
        keepUnknown(world, Set.of("terrain", "weather"), "world.");
        return sheet(id, text(world, "terrain", "world.terrain"), text(world, "weather", "world.weather"));
    }

    private PlaceSheet sheet(String id, String terrain, String weather) {
        Fact<Double> coldest = number("temperatureMin", "K", false);
        Fact<Double> hottest = number("temperatureMax", "K", false);
        if (coldest instanceof Fact.Known<Double> min && hottest instanceof Fact.Known<Double> max) {
            check(min.value() <= max.value(), "temperatureMin is above temperatureMax");
        }
        Optional<Boolean> realmEntry = Optional.empty();
        Optional<Boolean> realmPortal = Optional.empty();
        Optional<Boolean> realmDeath = Optional.empty();
        Optional<String> realmDeathStanding = Optional.empty();
        Optional<Double> realmDeathAtMost = Optional.empty();
        Optional<Double> realmDeathAtLeast = Optional.empty();
        if (sheet.has("realm") && flag(sheet, "place", "place", true)) {
            JsonObject rules = object(sheet.get("realm"), "realm");
            for (String field : rules.keySet()) {
                boolean layerOnly = NOT_SEPARATED.contains(field)
                        || Set.of("useBlocks", "stayOnDeath", "watchers").contains(field);
                for (Realm.Channel channel : Realm.Channel.values()) {
                    layerOnly |= channel.field().equals(field);
                }
                check(!layerOnly, "realm." + field + " is only for layers");
            }
            onlyKeys(rules, Set.of("playersMayEnter", "portal", "death"), "realm.");
            realmEntry = Optional.of(flag(rules, "playersMayEnter", "realm.playersMayEnter", false));
            realmPortal = Optional.of(flag(rules, "portal", "realm.portal", false));
            if (rules.has("death")) {
                JsonObject death = object(rules.get("death"), "realm.death");
                onlyKeys(death, Set.of("standing", "atMost", "atLeast"), "realm.death.");
                Optional<String> standing = Optional.empty();
                Optional<Double> atMost = Optional.empty();
                Optional<Double> atLeast = Optional.empty();
                if (death.has("standing")) {
                    standing = Optional.of(idIn(death, "standing", "realm.death.standing"));
                }
                if (death.has("atMost")) {
                    atMost = Optional.of(number(death.get("atMost"), "realm.death.atMost"));
                }
                if (death.has("atLeast")) {
                    atLeast = Optional.of(number(death.get("atLeast"), "realm.death.atLeast"));
                }
                if ((atMost.isPresent() || atLeast.isPresent()) && standing.isEmpty()) {
                    check(false, "realm.death.atMost or realm.death.atLeast needs a standing");
                }
                if (standing.isPresent() && atMost.isEmpty() && atLeast.isEmpty()) {
                    check(false, "realm.death.standing needs atMost or atLeast");
                }
                if (atMost.isPresent() && atLeast.isPresent()) {
                    check(false, "realm.death.standing must have atMost or atLeast, not both");
                }
                // "death": {} takes every death, as in step 5.
                realmDeath = Optional.of(true);
                realmDeathStanding = standing;
                realmDeathAtMost = atMost;
                realmDeathAtLeast = atLeast;
            }
        }
        Optional<FixedSky> fixedSky = Optional.empty();
        if (sheet.has("eternal")) {
            String said = text(sheet, "eternal", "eternal");
            switch (said) {
                case "day" -> fixedSky = Optional.of(FixedSky.DAY);
                case "night" -> fixedSky = Optional.of(FixedSky.NIGHT);
                default -> throw new IllegalArgumentException("eternal must be day or night");
            }
        }
        return new PlaceSheet(
                id,
                text(sheet, "name", "name"),
                terrain,
                weather,
                number("gravity", "m/s2", true),
                number("pressure", "Pa", false),
                air(),
                coldest,
                hottest,
                number("sunlight", "W/m2", false),
                number("dayLength", "earth days", true),
                number("radiation", "mSv/day", false),
                flag(sheet, "floating", "floating", false),
                bodies(),
                extras(),
                number("airDensity", "kg/m3", false),
                planetWeather(),
                starlight(),
                realmEntry,
                realmEntry.isPresent() && sheet.has("in") ? Optional.of(idIn(sheet, "in", "in")) : Optional.empty(),
                realmPortal,
                realmDeath,
                realmDeathStanding,
                realmDeathAtMost,
                realmDeathAtLeast,
                fixedSky);
    }

    private Starlight starlight() {
        if (!sheet.has("starlight")) {
            return Starlight.DEFAULT;
        }
        JsonObject light = object(sheet.get("starlight"), "starlight");
        keepUnknown(light, Set.of("cold", "heat", "full"), "starlight.");
        return new Starlight(
                number(light.get("cold"), "starlight.cold"),
                number(light.get("heat"), "starlight.heat"),
                number(light.get("full"), "starlight.full"));
    }

    private List<PlanetWeather> planetWeather() {
        if (!sheet.has("planetWeather")) {
            return List.of();
        }
        Map<String, PlanetWeather> entries = new LinkedHashMap<>();
        int index = 0;
        for (JsonElement listed : list(sheet.get("planetWeather"), "planetWeather")) {
            String field = "planetWeather[" + index++ + "]";
            JsonObject entry = object(listed, field);
            keepUnknown(entry, Set.of("kind", "everyDays", "minutes", "strength", "weather"), field + ".");
            String kind = idIn(entry, "kind", field + ".kind");
            double everyDays = number(entry.get("everyDays"), field + ".everyDays");
            check(everyDays >= 1 && everyDays <= 1000, field + ".everyDays must be from 1 to 1000");
            double minutes = entry.has("minutes") ? number(entry.get("minutes"), field + ".minutes") : 0;
            check(
                    minutes == (int) minutes && minutes >= 0 && minutes <= SkyEvent.MAX_MINUTES,
                    field + ".minutes must be a whole number from 0 to " + SkyEvent.MAX_MINUTES);
            double strength = entry.has("strength") ? number(entry.get("strength"), field + ".strength") : 1;
            check(strength >= 0.1 && strength <= 3, field + ".strength must be from 0.1 to 3");
            Optional<String> weather =
                    entry.has("weather") ? Optional.of(text(entry, "weather", field + ".weather")) : Optional.empty();
            check(
                    entries.put(kind, new PlanetWeather(kind, everyDays, (int) minutes, strength, weather)) == null,
                    field + " has " + kind + " twice");
        }
        return List.copyOf(entries.values());
    }

    static boolean flag(JsonObject parent, String key, String field, boolean missing) {
        JsonElement value = parent.get(key);
        if (value == null) {
            return missing;
        }
        check(value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean(), field + " must be true or false");
        return value.getAsBoolean();
    }

    private List<Body> bodies() {
        if (!sheet.has("bodies")) {
            return List.of();
        }
        List<Body> bodies = new ArrayList<>();
        for (JsonElement entry : list(sheet.get("bodies"), "bodies")) {
            String field = "bodies[" + bodies.size() + "]";
            JsonObject body = object(entry, field);
            keepUnknown(body, Set.of("place", "position", "radius"), field + ".");
            String place = idIn(body, "place", field + ".place");
            JsonArray position = list(body.get("position"), field + ".position");
            check(position.size() == 3, field + ".position needs three numbers");
            double radius = number(body.get("radius"), field + ".radius");
            check(radius > 0, field + ".radius must be above zero");
            bodies.add(new Body(
                    place,
                    new Vec(
                            number(position.get(0), field + ".position"),
                            number(position.get(1), field + ".position"),
                            number(position.get(2), field + ".position")),
                    radius));
        }
        return List.copyOf(bodies);
    }

    private Fact<Double> number(String field, String unit, boolean aboveZero) {
        return number(sheet, field, field, unit, aboveZero);
    }

    private Fact<Double> number(JsonObject parent, String key, String field, String unit, boolean aboveZero) {
        Optional<Fact<Double>> unknown = unknown(parent, key, field, Set.of("value", "unit", "source", "note", "rule"));
        if (unknown.isPresent()) {
            return unknown.get();
        }
        JsonObject fact = object(parent.get(key), field);
        double value = number(fact.get("value"), field);
        check(aboveZero ? value > 0 : value >= 0, field + " must be " + (aboveZero ? "above zero" : "zero or more"));
        check(text(fact, "unit", field + ".unit").equals(unit), field + " must be in " + unit);
        return known(value, fact, field);
    }

    private Fact<Map<String, Double>> air() {
        Optional<Fact<Map<String, Double>>> unknown =
                unknown(sheet, "air", "air", Set.of("shares", "source", "note", "rule"));
        if (unknown.isPresent()) {
            return unknown.get();
        }
        JsonObject fact = object(sheet.get("air"), "air");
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
        return known(Map.copyOf(shares), fact, "air");
    }

    private <T> Fact<T> known(T value, JsonObject fact, String field) {
        if (fact.has("rule")) {
            check(!fact.has("source") && !fact.has("note"), field + " is a game rule, so it has no source or note");
            return new Fact.Known<>(value, text(fact, "rule", field + ".rule"), Optional.empty(), true);
        }
        return new Fact.Known<>(value, note(fact, field), sourceOf(fact, field));
    }

    /** @param parts what a known value may have */
    private <T> Optional<Fact<T>> unknown(JsonObject parent, String key, String field, Set<String> parts) {
        if (!parent.has(key)) {
            return Optional.of(new Fact.Unknown<>("Not given"));
        }
        JsonObject fact = object(parent.get(key), field);
        fact.entrySet().stream()
                .filter(part -> !part.getKey().equals("unknown") && !parts.contains(part.getKey()))
                .forEach(part -> keep(field + ".", part));
        if (!fact.has("unknown")) {
            return Optional.empty();
        }
        check(parts.stream().noneMatch(fact::has), field + " is marked unknown but also has other entries");
        return Optional.of(new Fact.Unknown<>(text(fact, "unknown", field + ".unknown")));
    }

    private Optional<Fact.Source> sourceOf(JsonObject fact, String field) {
        if (!fact.has("source") && setByAdmin.contains(field.split("\\.")[0])) {
            return Optional.empty();
        }
        String id = text(fact, "source", field + ".source");
        check(sources.containsKey(id), field + " names the source \"" + id + "\", which is not in sources");
        return Optional.of(sources.get(id));
    }

    private Fact.Source source(String id, JsonElement value) {
        String field = "sources." + id;
        JsonObject source = object(value, field);
        keepUnknown(source, Set.of("url", "checked"), field + ".");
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

    static double number(JsonElement value, String field) {
        check(
                value != null
                        && value.isJsonPrimitive()
                        && value.getAsJsonPrimitive().isNumber(),
                field + " needs a number");
        double number = value.getAsDouble();
        check(Double.isFinite(number), field + " is too large");
        return number;
    }

    static String text(JsonObject parent, String key, String field) {
        JsonElement value = parent.get(key);
        check(
                value != null
                        && value.isJsonPrimitive()
                        && value.getAsJsonPrimitive().isString()
                        && !value.getAsString().isBlank(),
                field + " needs a text");
        return value.getAsString();
    }

    static JsonArray list(JsonElement value, String field) {
        check(value != null && value.isJsonArray(), field + " must be a [ ] list");
        return value.getAsJsonArray();
    }

    static JsonObject object(JsonElement value, String field) {
        check(value != null && value.isJsonObject(), field + " must be a { } block");
        return value.getAsJsonObject();
    }

    private void keepUnknown(JsonObject object, Set<String> known, String prefix) {
        object.entrySet().stream()
                .filter(part -> !known.contains(part.getKey()))
                .forEach(part -> keep(prefix, part));
    }

    private void keep(String prefix, Map.Entry<String, JsonElement> part) {
        extras.put(prefix + part.getKey(), part.getValue().toString());
    }

    static void onlyKeys(JsonObject object, Set<String> allowed, String prefix) {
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
