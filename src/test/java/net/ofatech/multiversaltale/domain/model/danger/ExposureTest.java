package net.ofatech.multiversaltale.domain.model.danger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class ExposureTest {

    private static final Fact<Double> VACUUM = known(0);
    private static final Fact<Double> SHADE = known(116);
    private static final Fact<Double> SUNLIGHT = known(1361);
    private static final Fact<Double> UNKNOWN = new Fact.Unknown<>("?");

    private static final Exposure IN_SUN = space(true);
    private static final Exposure IN_SHADE = space(false);

    @Test
    void sunlightNearEarthHeatsADarkSurfaceTo394Kelvin() {
        assertThat(Exposure.sunTemperature(1361)).isCloseTo(394, within(0.5));
    }

    @Test
    void noLightAtAllIsAsColdAsItGets() {
        assertThat(Exposure.sunTemperature(0)).isZero();
    }

    @Test
    void theSunBurnsAndTheShadeFreezes() {
        assertThat(IN_SUN.strength(Danger.HEAT)).isCloseTo(1, within(0.01));
        assertThat(IN_SUN.strength(Danger.COLD)).isZero();
        assertThat(IN_SHADE.strength(Danger.COLD)).isEqualTo(1);
        assertThat(IN_SHADE.strength(Danger.HEAT)).isZero();
    }

    @ParameterizedTest
    @CsvSource({
        "273.15, 0, 0",
        "194.65, 0.5, 0",
        "116.15, 1, 0",
        "3, 1, 0",
        "318.15, 0, 0",
        "356.15, 0, 0.5",
        "500, 0, 1"
    })
    void coldAndHeatGrowInAStraightLine(double kelvin, double cold, double heat) {
        Exposure shade =
                Exposure.of(VACUUM, Air.NOT_BREATHABLE, known(kelvin), UNKNOWN, SUNLIGHT, UNKNOWN, false, false);

        assertThat(shade.strength(Danger.COLD)).isCloseTo(cold, within(1e-9));
        assertThat(shade.strength(Danger.HEAT)).isCloseTo(heat, within(1e-9));
    }

    @ParameterizedTest
    @CsvSource({
        "0, true, 0, 1",
        "99, true, 0, 1",
        "100, true, 0.198, 0",
        "636, true, 0.198, 0",
        "636, false, 0.568, 0",
        "6200, true, 0.198, 0",
        "6265, true, 0.198, 0",
        "6266, true, 0.198, 0",
        "162000, false, 0.568, 0"
    })
    void inAirNobodyCanBreatheTheSheetsDayAndNightValuesAreTheTemperature(
            double pascal, boolean inSun, double cold, double heat) {
        Exposure here =
                Exposure.of(known(pascal), Air.NOT_BREATHABLE, known(184), known(242), SUNLIGHT, UNKNOWN, inSun, false);

        assertThat(here.strength(Danger.COLD)).isCloseTo(cold, within(0.001));
        assertThat(here.strength(Danger.HEAT)).isCloseTo(heat, within(0.01));
    }

    @Test
    void thinAirWithAnUnknownDayValueSaysNothingAboutTheSun() {
        Exposure here = Exposure.of(known(636), Air.UNKNOWN, known(184), UNKNOWN, SUNLIGHT, UNKNOWN, true, false);

        assertThat(here.strength(Danger.HEAT)).isZero();
        assertThat(here.strength(Danger.COLD)).isZero();
    }

    @Test
    void anUnknownShadeIsAsColdAsTheSunWhereNoAirHoldsTheHeatAndNeverHot() {
        for (double sunlight : new double[] {50, 1361, 5000}) {
            Exposure sun =
                    Exposure.of(VACUUM, Air.NOT_BREATHABLE, UNKNOWN, UNKNOWN, known(sunlight), UNKNOWN, true, false);
            Exposure shade =
                    Exposure.of(VACUUM, Air.NOT_BREATHABLE, UNKNOWN, UNKNOWN, known(sunlight), UNKNOWN, false, false);

            assertThat(shade.strength(Danger.COLD)).isEqualTo(sun.strength(Danger.COLD));
            assertThat(shade.strength(Danger.HEAT)).isZero();
        }
        assertThat(Exposure.of(VACUUM, Air.NOT_BREATHABLE, UNKNOWN, UNKNOWN, known(50), UNKNOWN, false, false)
                        .strength(Danger.COLD))
                .isPositive();
        assertThat(Exposure.of(known(636), Air.NOT_BREATHABLE, UNKNOWN, UNKNOWN, known(50), UNKNOWN, false, false)
                        .strength(Danger.COLD))
                .isZero();
    }

    @ParameterizedTest
    @CsvSource({"0, 1", "6265, 1", "6266, 1", "6267, 0", "101325, 0"})
    void pressureIsADangerBelowThePointWhereBodyWaterBoils(double pascal, double strength) {
        assertThat(Exposure.of(known(pascal), Air.UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, false, false)
                        .strength(Danger.PRESSURE))
                .isEqualTo(strength);
    }

    @Test
    void pressureFlipsJustAroundTheBodyWaterBoilingPressure() {
        // ScienceCore's constant is 47 mmHg = 6266.1528 Pa, 0.1528 Pa above the old 6266 Pa.
        double below = 6266.1527;
        double above = 6266.1529;
        assertThat(Exposure.of(known(below), Air.UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, false, false)
                        .strength(Danger.PRESSURE))
                .isEqualTo(1);
        assertThat(Exposure.of(known(above), Air.UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, false, false)
                        .strength(Danger.PRESSURE))
                .isEqualTo(0);
    }

    @Test
    void airNobodyCanBreatheWithAnUnknownPressureSaysNothingAboutTheTemperature() {
        Exposure here = Exposure.of(UNKNOWN, Air.NOT_BREATHABLE, known(94), known(94), SUNLIGHT, UNKNOWN, false, false);

        assertThat(here.strength(Danger.COLD)).isZero();
    }

    @Test
    void whereThereIsAirTheSunlightAloneSaysNothingAboutTheTemperature() {
        Exposure thick = Exposure.of(known(101_325), Air.BREATHABLE, SHADE, UNKNOWN, SUNLIGHT, UNKNOWN, true, false);

        assertThat(thick.strength(Danger.HEAT)).isZero();
        assertThat(thick.strength(Danger.COLD)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "100, 0.1", "1000, 1", "5000, 1"})
    void radiationGrowsUpToItsLimit(double level, double strength) {
        assertThat(Exposure.of(VACUUM, Air.UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, known(level), false, false)
                        .strength(Danger.RADIATION))
                .isEqualTo(strength);
    }

    static List<Danger> ourDangers() {
        return Danger.OURS;
    }

    @ParameterizedTest
    @MethodSource("ourDangers")
    void unknownNeverHarms(Danger danger) {
        assertThat(Exposure.of(UNKNOWN, Air.UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, true, false)
                        .strength(danger))
                .isZero();
        assertThat(Exposure.of(UNKNOWN, Air.UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, false, false)
                        .strength(danger))
                .isZero();
    }

    @Test
    void anUnknownSunlightOrShadeGivesNoTemperature() {
        assertThat(Exposure.of(VACUUM, Air.UNKNOWN, SHADE, UNKNOWN, UNKNOWN, UNKNOWN, true, false)
                        .strength(Danger.COLD))
                .isZero();
        assertThat(Exposure.of(VACUUM, Air.UNKNOWN, UNKNOWN, UNKNOWN, SUNLIGHT, UNKNOWN, false, false)
                        .strength(Danger.HEAT))
                .isZero();
    }

    @ParameterizedTest
    @CsvSource({"IMMUNE, 0", "RESISTANT, 0.5", "NORMAL, 1", "WEAK, 2", "STRONGER, 0"})
    void theRaceChangesTheSpeed(Rating rating, double factor) {
        assertThat(IN_SHADE.factors(danger -> rating, Suit.NONE, danger -> 1).get(Danger.COLD))
                .isEqualTo(factor);
    }

    @Test
    void theAdminChangesTheSpeedAndCanSwitchADangerOff() {
        Map<Danger, Double> factors = IN_SHADE.factors(
                danger -> Rating.WEAK,
                Suit.NONE,
                danger -> danger == Danger.PRESSURE ? 0 : danger == Danger.COLD ? 3 : 1);

        assertThat(factors.get(Danger.COLD)).isEqualTo(6);
        assertThat(factors.get(Danger.PRESSURE)).isZero();
        assertThat(factors.get(Danger.AIR)).isEqualTo(2);
    }

    @Test
    void aFullBasicSuitKeepsAHumanSafe() {
        assertThat(human(IN_SHADE, Suit.basic(Suit.BASIC_GAS)).values()).containsOnly(0.0);
        assertThat(human(IN_SUN, Suit.basic(Suit.BASIC_GAS)).values()).containsOnly(0.0);
    }

    @Test
    void aSuitWithoutGasStillKeepsOutTheCold() {
        Map<Danger, Double> factors = human(IN_SHADE, Suit.basic(0));

        assertThat(factors.get(Danger.PRESSURE)).isEqualTo(1);
        assertThat(factors.get(Danger.AIR)).isEqualTo(1);
        assertThat(factors.get(Danger.COLD)).isZero();
    }

    @Test
    void theBasicSuitStopsHalfOfTheRadiation() {
        Exposure hot = Exposure.of(VACUUM, Air.NOT_BREATHABLE, UNKNOWN, UNKNOWN, UNKNOWN, known(1000), false, false);

        assertThat(human(hot, Suit.basic(Suit.BASIC_GAS)).get(Danger.RADIATION)).isEqualTo(0.5);
    }

    @Test
    void aSuitOnlyMattersWhereTheRaceLacksSomething() {
        Suit thin = new Suit(Map.of(Danger.COLD.id(), 0.2), 0, 0, false);

        assertThat(IN_SHADE.factors(danger -> Rating.IMMUNE, thin, danger -> 1).get(Danger.COLD))
                .isZero();
        assertThat(IN_SHADE.factors(danger -> Rating.NORMAL, thin, danger -> 1).get(Danger.COLD))
                .isEqualTo(0.8);
    }

    @Test
    void aRealmWithBreathableAirAndNoTemperaturesDoesNothing() {
        Exposure here = Exposure.of(known(101_325), Air.BREATHABLE, UNKNOWN, UNKNOWN, SUNLIGHT, UNKNOWN, false, true);

        assertThat(here.strength(Danger.COLD)).isZero();
        assertThat(here.strength(Danger.HEAT)).isZero();
    }

    @Test
    void aRealmWithOnlyAMinimumGetsColdInTheShade() {
        Exposure here =
                Exposure.of(known(101_325), Air.BREATHABLE, known(194.65), UNKNOWN, UNKNOWN, UNKNOWN, false, true);

        assertThat(here.strength(Danger.COLD)).isCloseTo(0.5, within(1e-9));
        assertThat(here.strength(Danger.HEAT)).isZero();
    }

    @Test
    void aRealmWithOnlyAMaximumGetsHotInTheSun() {
        Exposure here =
                Exposure.of(known(101_325), Air.BREATHABLE, UNKNOWN, known(356.15), UNKNOWN, UNKNOWN, true, true);

        assertThat(here.strength(Danger.HEAT)).isCloseTo(0.5, within(1e-9));
        assertThat(here.strength(Danger.COLD)).isZero();
    }

    @Test
    void extremeRealmTemperaturesReachFullColdAndHeat() {
        assertThat(Exposure.of(known(101_325), Air.BREATHABLE, known(3), UNKNOWN, UNKNOWN, UNKNOWN, false, true)
                        .strength(Danger.COLD))
                .isEqualTo(1);
        assertThat(Exposure.of(known(101_325), Air.BREATHABLE, UNKNOWN, known(500), UNKNOWN, UNKNOWN, true, true)
                        .strength(Danger.HEAT))
                .isEqualTo(1);
    }

    @Test
    void comfortableRealmTemperaturesHarmNobody() {
        Exposure here =
                Exposure.of(known(101_325), Air.BREATHABLE, known(293), known(293), UNKNOWN, UNKNOWN, false, true);

        assertThat(here.strength(Danger.COLD)).isZero();
        assertThat(here.strength(Danger.HEAT)).isZero();
    }

    @Test
    void aPlanetWithBreathableAirAndExtremeTemperaturesDoesNothing() {
        Exposure here =
                Exposure.of(known(101_325), Air.BREATHABLE, known(3), known(500), UNKNOWN, UNKNOWN, true, false);

        assertThat(here.strength(Danger.COLD)).isZero();
        assertThat(here.strength(Danger.HEAT)).isZero();
    }

    @Test
    void suitAndRaceProtectionStillProtectInARealm() {
        Exposure cold =
                Exposure.of(known(101_325), Air.BREATHABLE, known(116.15), UNKNOWN, UNKNOWN, UNKNOWN, false, true);

        assertThat(cold.factors(danger -> Rating.IMMUNE, Suit.NONE, danger -> 1).get(Danger.COLD))
                .isZero();
        assertThat(cold.factors(danger -> Rating.NORMAL, Suit.basic(0), danger -> 1)
                        .get(Danger.COLD))
                .isZero();
        assertThat(cold.factors(danger -> Rating.NORMAL, Suit.NONE, danger -> 0).get(Danger.COLD))
                .isZero();
    }

    @ParameterizedTest
    @CsvSource({
        "273.15, 0, 0",
        "273.14, 0, 1",
        "272.15, 0, 1",
        "3, 0, 1",
        "100, 0, 1",
        "293, 0, 0",
        "318.15, 0, 0",
        "356.15, 0, 0",
        "500, 0, 0"
    })
    void coldWaterRaisesColdToStrongestBelowZeroC(double kelvin, double dryCold, double wetCold) {
        // Breathable air, no realm: the place's own temperature does nothing. Only cold water adds cold.
        Fact<Double> shade = known(kelvin);
        Exposure dry = Exposure.of(known(101_325), Air.BREATHABLE, shade, UNKNOWN, UNKNOWN, UNKNOWN, false, false);
        assertThat(dry.strength(Danger.COLD)).isCloseTo(dryCold, within(1e-9));

        Exposure wet = Exposure.coldWater(dry, shade, true);
        assertThat(wet.strength(Danger.COLD)).isCloseTo(wetCold, within(1e-9));
    }

    @Test
    void coldWaterInARealmRaisesColdToStrongest() {
        // A realm's own cold counts; cold water on top reaches the strongest.
        Fact<Double> shade = known(194.65);
        Exposure dry = Exposure.of(known(101_325), Air.BREATHABLE, shade, UNKNOWN, UNKNOWN, UNKNOWN, false, true);
        assertThat(dry.strength(Danger.COLD)).isCloseTo(0.5, within(1e-9));
        Exposure wet = Exposure.coldWater(dry, shade, true);
        assertThat(wet.strength(Danger.COLD)).isEqualTo(1);
    }

    @Test
    void coldWaterColdestUnknownChangesNothing() {
        Exposure dry = Exposure.of(known(101_325), Air.BREATHABLE, UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN, false, false);
        assertThat(dry.strength(Danger.COLD)).isZero();
        Exposure wet = Exposure.coldWater(dry, UNKNOWN, true);
        assertThat(wet.strength(Danger.COLD)).isZero();
    }

    @Test
    void coldWaterNotBreathableAirWithKnownPressureIsFullCold() {
        Fact<Double> shade = known(273.15 - 1);
        Exposure wet = Exposure.coldWater(
                Exposure.of(known(101_325), Air.NOT_BREATHABLE, shade, UNKNOWN, UNKNOWN, UNKNOWN, false, false),
                shade,
                true);
        assertThat(wet.strength(Danger.COLD)).isEqualTo(1);
    }

    @Test
    void coldWaterInTheSunWithWarmDayAndColdColdestIsFullCold() {
        Fact<Double> shade = known(273.15 - 1);
        Exposure wet = Exposure.coldWater(
                Exposure.of(known(101_325), Air.BREATHABLE, shade, known(318.15), UNKNOWN, UNKNOWN, true, false),
                shade,
                true);
        assertThat(wet.strength(Danger.COLD)).isEqualTo(1);
        assertThat(wet.strength(Danger.HEAT)).isZero();
    }

    @Test
    void aSuitAndASealedRoomProtectFromColdWaterAsFromOtherCold() {
        Suit basic = Suit.basic(Suit.BASIC_GAS);
        Fact<Double> shade = known(116.15);
        Exposure wet = Exposure.coldWater(
                Exposure.of(known(101_325), Air.BREATHABLE, shade, UNKNOWN, UNKNOWN, UNKNOWN, false, true),
                shade,
                true);
        assertThat(wet.factors(danger -> Rating.NORMAL, basic, danger -> 1).get(Danger.COLD))
                .isZero();
        assertThat(wet.factors(danger -> Rating.NORMAL, Suit.NONE, danger -> 0).get(Danger.COLD))
                .isZero();
    }

    @Test
    void coldWaterDoesNotChangeAlreadyFullCold() {
        // Cold water only raises cold; already full cold stays full.
        Fact<Double> shade = known(116.15);
        Exposure full = Exposure.of(known(101_325), Air.BREATHABLE, shade, UNKNOWN, UNKNOWN, UNKNOWN, false, true);
        assertThat(full.strength(Danger.COLD)).isCloseTo(1, within(1e-9));
        Exposure wet = Exposure.coldWater(full, shade, true);
        assertThat(wet.strength(Danger.COLD)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"true", "false"})
    void pressureKillsAHumanLongBeforeColdOrHeat(boolean inSun) {
        Map<Danger, Double> factors = human(space(inSun), Suit.NONE);
        Meters meters = Meters.EMPTY;
        double health = 1;
        int seconds = 0;
        while (health > 1e-9) {
            Meters.Step step = meters.after(Danger.OURS, factors, 1);
            meters = step.meters();
            assertThat(step.harm().keySet()).isSubsetOf(Danger.PRESSURE);
            health -= step.harm().getOrDefault(Danger.PRESSURE, 0.0);
            seconds++;
        }

        assertThat(seconds).isEqualTo(30);
    }

    private static Map<Danger, Double> human(Exposure exposure, Suit suit) {
        return exposure.factors(danger -> Rating.NORMAL, suit, danger -> 1);
    }

    private static Exposure space(boolean inSun) {
        return Exposure.of(VACUUM, Air.NOT_BREATHABLE, SHADE, UNKNOWN, SUNLIGHT, UNKNOWN, inSun, false);
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }
}
