package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.LongStream;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SkyAgendaTest {

    @Test
    void aSheetsWeatherComesAsOftenAsItSays() {
        PlanetWeather storm = new PlanetWeather(PlanetWeather.STORM, 4, 0, 1, Optional.empty());

        SkyEvent event = storm.event(new PlaceSheet(
                        "test:rock",
                        "name",
                        "terrain",
                        "weather",
                        unknown(),
                        new Fact.Known<>(600.0, "Pa", Optional.empty()),
                        new Fact.Unknown<>("?"),
                        unknown(),
                        unknown(),
                        unknown(),
                        unknown(),
                        unknown(),
                        false,
                        List.of()))
                .orElseThrow();

        assertThat(event.chance()).isEqualTo(0.25);
    }

    private static Fact<Double> unknown() {
        return new Fact.Unknown<>("?");
    }

    private static final String EARTH = SkyEvent.MAIN_WORLD;
    private static final SkyModel MODEL = new SkyModel(
            new SkyRules(Month.FIVE, false, OptionalInt.empty(), EclipseRate.OFTEN),
            Optional.of(new EclipseLimits(1.474, 0.946, 0.428, 5.145, 0.267, 0.259)));

    private static final SkyModel REAL_MODEL = new SkyModel(
            new SkyRules(Month.REAL, true, OptionalInt.empty(), EclipseRate.REAL),
            Optional.of(new EclipseLimits(1.474, 0.946, 0.428, 5.145, 0.267, 0.259)));

    private static SkyEvent.Builder event(String id, SkyMoment when) {
        return SkyEvent.builder(id, id, when);
    }

    private static SkyAgenda agenda(SkyEvent... events) {
        return new SkyAgenda(MODEL, List.of(events), 7);
    }

    private static List<String> running(SkyAgenda agenda, double day) {
        return agenda.running(EARTH, day).stream()
                .map(found -> found.event().id())
                .toList();
    }

    @ParameterizedTest
    @ValueSource(doubles = {2.8, 3.0, 3.19})
    void aNightEventRunsFromSunsetToSunrise(double day) {
        assertThat(agenda(event("test:a", SkyMoment.NIGHT).build()).running(EARTH, day))
                .singleElement()
                .satisfies(found -> {
                    assertThat(found.start()).isCloseTo(2.8, within(1e-9));
                    assertThat(found.end()).isCloseTo(3.2, within(1e-9));
                });
    }

    @ParameterizedTest
    @ValueSource(doubles = {2.79, 3.2, 3.5})
    void aNightEventDoesNotRunByDay(double day) {
        assertThat(running(agenda(event("test:a", SkyMoment.NIGHT).build()), day))
                .isEmpty();
    }

    @Test
    void anyTimeComesOnceADayAtATimeTheSeedDraws() {
        SkyEvent gust = event("test:a", SkyMoment.ANY_TIME).minutes(1).build();
        List<Double> times = new java.util.ArrayList<>();
        for (long day = 3; day < 13; day++) {
            double start =
                    agenda(gust).next(EARTH, "test:a", day - 1e-9).orElseThrow().start();
            assertThat(start).isBetween((double) day, day + 1.0);
            times.add(start - day);
            // The same after a restart.
            assertThat(agenda(gust).running(EARTH, start)).singleElement();
        }
        assertThat(times.stream().distinct().count()).isGreaterThan(5);
        assertThat(gust.timeOfDay(7, 3)).isNotEqualTo(gust.timeOfDay(8, 3));
    }

    @Test
    void theTimeOfARareOneIsNotTiedToTheDraw() {
        SkyEvent rare = event("test:a", SkyMoment.ANY_TIME).chance(0.1).build();

        List<Double> times = LongStream.range(0, 2000)
                .filter(day -> rare.comes(7, day))
                .mapToObj(day -> rare.timeOfDay(7, day))
                .toList();

        assertThat(times).anyMatch(time -> time > 0.5);
    }

    @Test
    void itsMinutesReplaceTheNaturalLength() {
        SkyAgenda short_ = agenda(event("test:a", SkyMoment.NIGHT).minutes(60).build());
        SkyAgenda long_ =
                agenda(event("test:a", SkyMoment.NEW_MOON).minutes(2 * 1440).build());

        assertThat(running(short_, 2.83)).containsExactly("test:a");
        assertThat(running(short_, 2.85)).isEmpty();
        assertThat(running(long_, 5.7)).containsExactly("test:a");
        assertThat(running(long_, 5.9)).isEmpty();
    }

    @Test
    void theFullMoonNightIsTheOneWhoseMidnightIsClosest() {
        SkyAgenda agenda = agenda(event("test:full", SkyMoment.FULL_MOON).build());

        assertThat(running(agenda, 1)).containsExactly("test:full");
        assertThat(running(agenda, 2)).isEmpty();
        assertThat(agenda.next(EARTH, "test:full", 1).orElseThrow().start()).isCloseTo(5.8, within(1e-9));
    }

    @Test
    void ofTwoMidnightsAsCloseToTheNewMoonTheLaterOneCounts() {
        SkyAgenda agenda = agenda(event("test:new", SkyMoment.NEW_MOON).build());

        assertThat(agenda.next(EARTH, "test:new", 0).orElseThrow().start()).isCloseTo(3.8, within(1e-9));
    }

    @Test
    void anEclipseEventLastsAsLongAsTheEclipse() {
        Eclipse eclipse = MODEL.nextEclipse(EclipseKind.SOLAR, 0).orElseThrow();
        SkyAgenda agenda = agenda(event("test:sun", SkyMoment.SOLAR_ECLIPSE).build());

        SkyAgenda.Occurrence next = agenda.next(EARTH, "test:sun", 0).orElseThrow();

        assertThat(next.start()).isEqualTo(eclipse.start());
        assertThat(next.end()).isEqualTo(eclipse.end());
        assertThat(running(agenda, eclipse.middle())).containsExactly("test:sun");
        assertThat(running(agenda, eclipse.end())).isEmpty();
    }

    @Test
    void aLunarEclipseEventFollowsTheLunarOnes() {
        Eclipse eclipse = MODEL.nextEclipse(EclipseKind.LUNAR, 0).orElseThrow();

        assertThat(running(agenda(event("test:moon", SkyMoment.LUNAR_ECLIPSE).build()), eclipse.middle()))
                .containsExactly("test:moon");
    }

    @Test
    void theOneShownComesFirstInEveryOrderOfLoading() {
        SkyEvent low = event("test:a", SkyMoment.NIGHT).build();
        SkyEvent high = event("test:z", SkyMoment.NIGHT).rank(1).build();
        SkyEvent second = event("test:b", SkyMoment.NIGHT).build();

        assertThat(running(agenda(low, high, second), 3)).containsExactly("test:z", "test:a", "test:b");
        assertThat(running(agenda(second, high, low), 3)).containsExactly("test:z", "test:a", "test:b");
    }

    @Test
    void anEventIsSeenOnlyInItsPlaces() {
        SkyAgenda agenda =
                agenda(event("test:a", SkyMoment.NIGHT).places("test:mars").build());

        assertThat(running(agenda, 3)).isEmpty();
        assertThat(agenda.running("test:mars", 3)).hasSize(1);
        assertThat(agenda.next(EARTH, "test:a", 0)).isEmpty();
    }

    @Test
    void chanceFollowsFromSeedEventAndNight() {
        SkyEvent half = event("test:a", SkyMoment.NIGHT).chance(0.5).build();

        assertThat(LongStream.range(1, 200)
                        .filter(night -> !running(agenda(half), night).isEmpty()))
                .containsExactlyElementsOf(LongStream.range(1, 200)
                        .filter(night -> half.comes(7, night))
                        .boxed()
                        .toList());
    }

    @Test
    void nextIsTheOneThatHasNotBegun() {
        SkyAgenda agenda = agenda(event("test:a", SkyMoment.NIGHT).build());

        assertThat(agenda.next(EARTH, "test:a", 3).orElseThrow().start()).isCloseTo(3.8, within(1e-9));
        assertThat(agenda.next(EARTH, "test:a", 2.5).orElseThrow().start()).isCloseTo(2.8, within(1e-9));
    }

    @Test
    void anEventLongerThanTheWayToTheNextOneRunsOnlyOnce() {
        SkyAgenda agenda =
                agenda(event("test:a", SkyMoment.NIGHT).minutes(3 * 1440).build());

        assertThat(agenda.running(EARTH, 6))
                .singleElement()
                .satisfies(found -> assertThat(found.start()).isCloseTo(5.8, within(1e-9)));
    }

    @Test
    void anOlderOneStillRunsWhenTheNewerOnesDoNotCome() {
        SkyEvent rare =
                event("test:a", SkyMoment.NIGHT).minutes(3 * 1440).chance(0.3).build();
        long night = LongStream.range(1, 1000)
                .filter(n -> rare.comes(7, n) && !rare.comes(7, n + 1) && !rare.comes(7, n + 2))
                .findFirst()
                .orElseThrow();

        assertThat(running(agenda(rare), night + 2.5)).containsExactly("test:a");
    }

    @Test
    void theChanceOfAnEclipseEventFollowsTheNightOfItsMiddle() {
        SkyEvent half = event("test:sun", SkyMoment.SOLAR_ECLIPSE).chance(0.5).build();
        Eclipse eclipse = MODEL.nextEclipse(EclipseKind.SOLAR, 0).orElseThrow();
        for (int i = 0; i < 30; i++) {
            long night = (long) Math.floor(eclipse.middle() + 0.5);

            assertThat(running(agenda(half), eclipse.middle())).hasSize(half.comes(7, night) ? 1 : 0);
            eclipse = MODEL.nextEclipse(EclipseKind.SOLAR, eclipse.end()).orElseThrow();
        }
    }

    @Test
    void thereIsNoNextOneForWhatNeverComes() {
        SkyAgenda agenda = agenda(
                event("test:hand", SkyMoment.NEVER).minutes(10).build(),
                event("test:no", SkyMoment.NIGHT).chance(0).build(),
                event("test:full", SkyMoment.FULL_MOON).chance(0).build());

        for (String id : Set.of("test:hand", "test:no", "test:full", "test:unknown")) {
            assertThat(agenda.next(EARTH, id, 0)).as(id).isEmpty();
        }
        for (double day : new double[] {0.8, 1, 2.8, 5.8}) {
            assertThat(running(agenda, day)).as("day " + day).isEmpty();
        }
    }

    @Test
    void theMoonTurnsRedOnlyWhenTheEclipseIsTotal() {
        SkyEvent lunar = event("test:lunar", SkyMoment.LUNAR_ECLIPSE)
                .weather("MT_Lunar_Eclipse")
                .build();

        assertThat(weatherAt(lunar, firstLunar(true))).isEqualTo("MT_Lunar_Eclipse");
        assertThat(weatherAt(lunar, firstLunar(false))).isEqualTo("MT_Lunar_Eclipse_Partial");
        // An admin's or another mod's own weather is theirs to choose.
        SkyEvent other =
                event("test:other", SkyMoment.LUNAR_ECLIPSE).weather("Void").build();
        assertThat(weatherAt(other, firstLunar(false))).isEqualTo("Void");
    }

    @Test
    void theMoonSeesTheEarthCoverTheSunWithItsOwnWeatherAndItIsDarkerOnlyWhenTotal() {
        SkyEvent moon = event("test:moon_eclipse", SkyMoment.LUNAR_ECLIPSE)
                .weather("MT_Moon_Eclipse")
                .places("multiversaltale:moon")
                .build();

        assertThat(moonWeatherAt(moon, firstLunar(true))).isEqualTo("MT_Moon_Eclipse");
        assertThat(moonWeatherAt(moon, firstLunar(false))).isEqualTo("MT_Moon_Eclipse_Partial");
    }

    private static String moonWeatherAt(SkyEvent event, Eclipse eclipse) {
        return new SkyAgenda(REAL_MODEL, List.of(event), 7)
                .running("multiversaltale:moon", eclipse.middle())
                .get(0)
                .event()
                .weather()
                .orElseThrow();
    }

    private static Eclipse firstLunar(boolean total) {
        return LongStream.range(0, 2000)
                .mapToObj(meeting -> REAL_MODEL.eclipse(EclipseKind.LUNAR, meeting))
                .flatMap(Optional::stream)
                .filter(eclipse -> eclipse.total() == total)
                .findFirst()
                .orElseThrow();
    }

    private static String weatherAt(SkyEvent event, Eclipse eclipse) {
        return new SkyAgenda(REAL_MODEL, List.of(event), 7)
                .running(EARTH, eclipse.middle())
                .get(0)
                .event()
                .weather()
                .orElseThrow();
    }
}
