package net.ofatech.multiversaltale.domain.model.place;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;

/**
 * What a place is like.
 *
 * @param name translation key
 * @param terrain id of the terrain file
 * @param weather id of the weather file
 * @param gravity m/s2
 * @param pressure Pa
 * @param air share of each gas, from 0 to 1
 * @param temperatureMin K
 * @param temperatureMax K
 * @param sunlight W/m2
 * @param dayLength Earth days from sunrise to sunrise
 * @param radiation mSv/day
 * @param floating nothing falls here
 * @param bodies planets and moons nearby
 * @param extras fields of the sheet that we do not know, as JSON text
 * @param realmPlayersMayEnter the entry rule of a realm with its own land; empty for other places
 * @param realmParent the Places page parent of a realm with its own land, if declared
 * @param realmPortal whether a pack's portal may enter this own-land realm; empty for other places
 * @param realmDeath whether this own-land realm takes the deaths of players who die outside any realm;
 *                   empty for other places; {@code death}: {@code {}} in the sheet means every death
 * @param realmDeathStanding the standing a death must have, empty when every death matches
 * @param realmDeathAtMost the standing must be this or less; empty when not limited from above
 * @param realmDeathAtLeast the standing must be this or more; empty when not limited from below
 * @param fixedSky eternal day or night, empty when the place follows the world clock
 */
public record PlaceSheet(
        String id,
        String name,
        String terrain,
        String weather,
        Fact<Double> gravity,
        Fact<Double> pressure,
        Fact<Map<String, Double>> air,
        Fact<Double> temperatureMin,
        Fact<Double> temperatureMax,
        Fact<Double> sunlight,
        Fact<Double> dayLength,
        Fact<Double> radiation,
        boolean floating,
        List<Body> bodies,
        Map<String, String> extras,
        Fact<Double> airDensity,
        List<PlanetWeather> planetWeather,
        Starlight starlight,
        Optional<Boolean> realmPlayersMayEnter,
        Optional<String> realmParent,
        Optional<Boolean> realmPortal,
        Optional<Boolean> realmDeath,
        Optional<String> realmDeathStanding,
        Optional<Double> realmDeathAtMost,
        Optional<Double> realmDeathAtLeast,
        Optional<FixedSky> fixedSky) {

    /** The terrain of a place with no ground. */
    public static final String NO_TERRAIN = "none";

    public PlaceSheet(
            String id,
            String name,
            String terrain,
            String weather,
            Fact<Double> gravity,
            Fact<Double> pressure,
            Fact<Map<String, Double>> air,
            Fact<Double> temperatureMin,
            Fact<Double> temperatureMax,
            Fact<Double> sunlight,
            Fact<Double> dayLength,
            Fact<Double> radiation,
            boolean floating,
            List<Body> bodies,
            Map<String, String> extras,
            Fact<Double> airDensity,
            List<PlanetWeather> planetWeather,
            Starlight starlight) {
        this(
                id,
                name,
                terrain,
                weather,
                gravity,
                pressure,
                air,
                temperatureMin,
                temperatureMax,
                sunlight,
                dayLength,
                radiation,
                floating,
                bodies,
                extras,
                airDensity,
                planetWeather,
                starlight,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    public PlaceSheet(
            String id,
            String name,
            String terrain,
            String weather,
            Fact<Double> gravity,
            Fact<Double> pressure,
            Fact<Map<String, Double>> air,
            Fact<Double> temperatureMin,
            Fact<Double> temperatureMax,
            Fact<Double> sunlight,
            Fact<Double> dayLength,
            Fact<Double> radiation,
            boolean floating,
            List<Body> bodies,
            Map<String, String> extras,
            Fact<Double> airDensity,
            List<PlanetWeather> planetWeather) {
        this(
                id,
                name,
                terrain,
                weather,
                gravity,
                pressure,
                air,
                temperatureMin,
                temperatureMax,
                sunlight,
                dayLength,
                radiation,
                floating,
                bodies,
                extras,
                airDensity,
                planetWeather,
                Starlight.DEFAULT);
    }

    public PlaceSheet(
            String id,
            String name,
            String terrain,
            String weather,
            Fact<Double> gravity,
            Fact<Double> pressure,
            Fact<Map<String, Double>> air,
            Fact<Double> temperatureMin,
            Fact<Double> temperatureMax,
            Fact<Double> sunlight,
            Fact<Double> dayLength,
            Fact<Double> radiation,
            boolean floating,
            List<Body> bodies,
            Map<String, String> extras,
            Fact<Double> airDensity) {
        this(
                id,
                name,
                terrain,
                weather,
                gravity,
                pressure,
                air,
                temperatureMin,
                temperatureMax,
                sunlight,
                dayLength,
                radiation,
                floating,
                bodies,
                extras,
                airDensity,
                List.of());
    }

    public PlaceSheet(
            String id,
            String name,
            String terrain,
            String weather,
            Fact<Double> gravity,
            Fact<Double> pressure,
            Fact<Map<String, Double>> air,
            Fact<Double> temperatureMin,
            Fact<Double> temperatureMax,
            Fact<Double> sunlight,
            Fact<Double> dayLength,
            Fact<Double> radiation,
            boolean floating,
            List<Body> bodies,
            Map<String, String> extras) {
        this(
                id,
                name,
                terrain,
                weather,
                gravity,
                pressure,
                air,
                temperatureMin,
                temperatureMax,
                sunlight,
                dayLength,
                radiation,
                floating,
                bodies,
                extras,
                new Fact.Unknown<>("no source gives it"));
    }

    public PlaceSheet(
            String id,
            String name,
            String terrain,
            String weather,
            Fact<Double> gravity,
            Fact<Double> pressure,
            Fact<Map<String, Double>> air,
            Fact<Double> temperatureMin,
            Fact<Double> temperatureMax,
            Fact<Double> sunlight,
            Fact<Double> dayLength,
            Fact<Double> radiation,
            boolean floating,
            List<Body> bodies) {
        this(
                id,
                name,
                terrain,
                weather,
                gravity,
                pressure,
                air,
                temperatureMin,
                temperatureMax,
                sunlight,
                dayLength,
                radiation,
                floating,
                bodies,
                Map.of());
    }

    /**
     * A field that we do not know, as JSON text.
     *
     * @param field like {@code mymod:tier}, or {@code orbit.mymod:tier} inside a block
     */
    public Optional<String> extra(String field) {
        return Optional.ofNullable(extras.get(field));
    }

    /** Name of this place's world in Hytale. */
    public String worldName() {
        return id.replace(':', '_');
    }

    /**
     * The name to show, or the id made readable if the name has no translation.
     *
     * @param translate gives the key back when it has no text
     */
    public String title(UnaryOperator<String> translate) {
        String title = translate.apply(name);
        return title.equals(name) ? id.substring(id.indexOf(':') + 1).replace('_', ' ') : title;
    }

    /**
     * The fixed sky of this place, if any: the field if set, eternal day when floating without it,
     * empty when the place follows the world clock.
     */
    public Optional<FixedSky> sky() {
        return fixedSky.isPresent() ? fixedSky : floating ? Optional.of(FixedSky.DAY) : Optional.empty();
    }
}
