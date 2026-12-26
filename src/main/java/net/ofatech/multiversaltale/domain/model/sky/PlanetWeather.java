package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;

/**
 * One kind of weather that a place's sheet asks for.
 *
 * @param everyDays the average gap in game days
 * @param minutes game minutes it lasts, 0 for the usual length
 * @param strength how often it strikes, once a kind can strike
 * @param weather a weather of Hytale to show in place of the kind's own
 */
public record PlanetWeather(String kind, double everyDays, int minutes, double strength, Optional<String> weather) {

    public static final String STORM = "multiversaltale:storm";
    public static final String AURORA = "multiversaltale:aurora";
    public static final String METEORS = "multiversaltale:meteors";
    public static final String TORNADO = "multiversaltale:tornado";
    public static final String DUST_STORM = "multiversaltale:dust_storm";

    // Meteors have none of their own: they fall out of the place's own sky.
    private static final Map<String, String> WEATHERS =
            Map.of(STORM, "Zone1_Storm", AURORA, "MT_Aurora", TORNADO, "Zone1_Storm", DUST_STORM, "Zone2_Sand_Storm");
    private static final Map<String, Integer> RANKS =
            Map.of(TORNADO, 50, METEORS, 40, DUST_STORM, 20, STORM, 10, AURORA, 5);

    private static final String MARS = "multiversaltale:mars";
    private static final String MARS_DUST = "MT_Mars_Dust_Storm";

    // A game rule: Mars passes, the Moon does not.
    private static final double THINNEST_AIR = 100;

    /** Why a kind cannot be in a place with this air pressure. Empty for a kind that can. */
    public static Optional<String> problem(String kind, Fact<Double> pressure) {
        if (!known(kind)) {
            return Optional.of("there is no weather kind " + kind);
        }
        if (METEORS.equals(kind)) {
            return Optional.empty();
        }
        return hasAir(pressure)
                ? Optional.empty()
                : Optional.of(kind + " needs air of " + (int) THINNEST_AIR + " Pa or more, and a known pressure");
    }

    /** Whether there is air enough for weather that needs it. */
    public static boolean hasAir(Fact<Double> pressure) {
        return pressure instanceof Fact.Known<Double> known && known.value() >= THINNEST_AIR;
    }

    /** Whether this kind can hurt, once an admin lets weather do that. */
    public static boolean hurts(String kind) {
        return STORM.equals(kind) || METEORS.equals(kind) || TORNADO.equals(kind);
    }

    public static boolean known(String kind) {
        return RANKS.containsKey(kind);
    }

    /** Its days counted as 48 real minutes each. At most one start in a day of the main world. */
    public PlanetWeather inRealTime(double mainDaySeconds) {
        return new PlanetWeather(kind, Math.max(1, everyDays * 2880 / mainDaySeconds), minutes, strength, weather);
    }

    /** The sky event this is in that place; empty where it does not fit. */
    public Optional<SkyEvent> event(PlaceSheet place) {
        if (problem(kind, place.pressure()).isPresent()) {
            return Optional.empty();
        }
        return Optional.of(event(
                place,
                "multiversaltale.sky." + kind.substring(kind.indexOf(':') + 1),
                weather.or(() -> Optional.ofNullable(
                        DUST_STORM.equals(kind) && MARS.equals(place.id()) ? MARS_DUST : WEATHERS.get(kind))),
                RANKS.get(kind)));
    }

    /** The same for a kind another mod added. */
    public Optional<SkyEvent> event(PlaceSheet place, WeatherKind added) {
        if (added.needsAir() && !hasAir(place.pressure())) {
            return Optional.empty();
        }
        return Optional.of(event(place, added.title(), weather.or(added::weather), RANKS.get(STORM)));
    }

    private SkyEvent event(PlaceSheet place, String name, Optional<String> shown, int rank) {
        return new SkyEvent(
                kind + "_" + place.worldName(),
                name,
                SkyMoment.ANY_TIME,
                1 / everyDays,
                Set.of(place.id()),
                minutes,
                shown.or(() -> Optional.ofNullable(place.weather())),
                rank,
                true,
                Optional.of(kind));
    }
}
