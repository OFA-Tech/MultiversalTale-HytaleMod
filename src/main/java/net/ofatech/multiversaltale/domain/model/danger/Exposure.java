package net.ofatech.multiversaltale.domain.model.danger;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.sciencecore.domain.science.Calculations;
import net.ofatech.sciencecore.domain.science.Constants;
import net.ofatech.sciencecore.domain.science.Unit;

/** How strong each danger is at one spot, from 0 to 1. What is unknown is no danger. */
public record Exposure(Map<Danger, Double> strengths, boolean starHeat) {

    public Exposure(Map<Danger, Double> strengths) {
        this(strengths, false);
    }

    /** Pa, 47 mmHg: body water starts to boil below it. NASA ebullism review 2023, page 7. */
    private static final double BOILING_PRESSURE = Constants.BODY_WATER_BOILING_PRESSURE;

    /** K. The strongest cold and heat are NASA's range for spacewalks, -157 to 121 C; the starts are game rules. */
    private static final double COLD_STARTS = Unit.CELSIUS.toSi(0);

    private static final double COLD_STRONGEST = Unit.CELSIUS.toSi(-157);
    private static final double HEAT_STARTS = Unit.CELSIUS.toSi(45);
    private static final double HEAT_STRONGEST = Unit.CELSIUS.toSi(121);

    /** mSv/day, a game rule. */
    private static final double RADIATION_STRONGEST = 1000;

    /**
     * @param pressure Pa
     * @param shade K, the temperature out of the sun
     * @param sunlight W/m2
     * @param radiation mSv/day
     */
    public static Exposure of(
            Fact<Double> pressure,
            Air air,
            Fact<Double> shade,
            Fact<Double> day,
            Fact<Double> sunlight,
            Fact<Double> radiation,
            boolean inSun,
            boolean realm) {
        Map<Danger, Double> strengths = new HashMap<>();
        if (air == Air.NOT_BREATHABLE) {
            strengths.put(Danger.AIR, 1.0);
        }
        if (radiation instanceof Fact.Known<Double> level) {
            strengths.put(Danger.RADIATION, share(level.value() / RADIATION_STRONGEST));
        }
        boolean tooThin = noPressure(pressure);
        if (tooThin) {
            strengths.put(Danger.PRESSURE, 1.0);
        }
        // With air to breathe around, we say nothing: the sunlight alone does not decide the temperature.
        // An own-land realm is the exception: its sheet's temperatures burn and freeze even with breathable air.
        boolean realmEvenWithBreathableAir = realm && air == Air.BREATHABLE;
        if (tooThin || (air == Air.NOT_BREATHABLE && pressure instanceof Fact.Known) || realmEvenWithBreathableAir) {
            // Any air at all holds the temperature, so the sun alone no longer sets it.
            boolean holds = PlanetWeather.hasAir(pressure);
            Fact<Double> inTheSun = holds ? day : sunlight;
            if ((inSun ? inTheSun : shade) instanceof Fact.Known<Double> source) {
                double kelvin = inSun && !holds ? sunTemperature(source.value()) : source.value();
                strengths.put(Danger.COLD, share((COLD_STARTS - kelvin) / (COLD_STARTS - COLD_STRONGEST)));
                strengths.put(Danger.HEAT, share((kelvin - HEAT_STARTS) / (HEAT_STRONGEST - HEAT_STARTS)));
            } else if (!inSun && !holds && sunlight instanceof Fact.Known<Double> light) {
                // Shade is no warmer than the sun, so the sun's cold is a safe least. It says nothing about heat.
                double most = sunTemperature(light.value());
                strengths.put(Danger.COLD, share((COLD_STARTS - most) / (COLD_STARTS - COLD_STRONGEST)));
            }
        }
        return new Exposure(strengths);
    }

    /** Cold water below 0 C is the strongest cold; applied after lit() too, so light cannot undo it. */
    public static Exposure coldWater(Exposure exposure, Fact<Double> shade, boolean inWater) {
        if (!inWater || !(shade instanceof Fact.Known<Double> coldest) || coldest.value() >= COLD_STARTS) {
            return exposure;
        }
        Map<Danger, Double> strengths = new HashMap<>(exposure.strengths);
        strengths.put(Danger.COLD, 1.0);
        return new Exposure(strengths, exposure.starHeat);
    }

    /**
     * In the vacuum around a star, the strength of its light decides cold and heat, not a measured temperature.
     *
     * @param light W/m2 of the stars here, shaded or not
     * @param shining W/m2 of those that nothing is in the way of
     */
    public Exposure lit(Starlight starlight, double light, double shining) {
        double heat = share((shining - starlight.heat()) / (starlight.full() - starlight.heat()));
        Map<Danger, Double> lit = new HashMap<>(strengths);
        lit.put(Danger.COLD, light < starlight.cold() ? 1.0 : 0);
        lit.put(Danger.HEAT, heat);
        return new Exposure(lit, heat > 0);
    }

    /** Whether a body needs a suit's pressure here. Unknown is a no. */
    public static boolean noPressure(Fact<Double> pressure) {
        return pressure instanceof Fact.Known<Double> known && known.value() < BOILING_PRESSURE;
    }

    /** K at which a dark surface facing the star gives off as much heat as it takes in. */
    static double sunTemperature(double sunlight) {
        // ScienceCore refuses light that is not above zero; a sheet may say zero, which is as cold as it gets.
        return sunlight > 0 ? Calculations.get().heat().sunlitTemperature(sunlight) : 0;
    }

    public Exposure without(Danger danger) {
        Map<Danger, Double> rest = new HashMap<>(strengths);
        rest.remove(danger);
        return new Exposure(rest, starHeat);
    }

    /** With strengths from elsewhere added on top, to 1 at most. */
    public Exposure plus(Map<Danger, Double> more) {
        Map<Danger, Double> sum = new HashMap<>(strengths);
        more.forEach((danger, strength) -> sum.merge(danger, strength, (one, two) -> share(one + two)));
        return new Exposure(sum, starHeat);
    }

    /** The higher strength of each danger. */
    public Exposure orWorse(Exposure other) {
        Map<Danger, Double> worse = new HashMap<>();
        for (Danger danger : all(other.strengths.keySet())) {
            worse.put(danger, Math.max(strength(danger), other.strength(danger)));
        }
        return new Exposure(worse, starHeat || other.starHeat);
    }

    public double strength(Danger danger) {
        return strengths.getOrDefault(danger, 0.0);
    }

    /**
     * How fast each danger acts on one player; 1 is a human without a suit at full strength.
     *
     * @param adminSpeed 0 when the danger is switched off
     */
    public Map<Danger, Double> factors(
            Function<Danger, Rating> ratings, Suit suit, ToDoubleFunction<Danger> adminSpeed) {
        Map<Danger, Double> factors = new HashMap<>();
        for (Danger danger : all(Set.of())) {
            factors.put(
                    danger,
                    strength(danger) * takes(ratings.apply(danger), suit, danger, adminSpeed.applyAsDouble(danger)));
        }
        return factors;
    }

    /** How much of a danger's strength reaches a player; 0 means it can do nothing to them. */
    public static double takes(Rating rating, Suit suit, Danger danger, double adminSpeed) {
        return rating.factor * (1 - suit.cover(danger)) * adminSpeed;
    }

    /** Ours and every other one that is here. */
    private Set<Danger> all(Set<Danger> more) {
        Set<Danger> all = new LinkedHashSet<>(Danger.OURS);
        all.addAll(strengths.keySet());
        all.addAll(more);
        return all;
    }

    private static double share(double value) {
        return Math.clamp(value, 0.0, 1.0);
    }
}
