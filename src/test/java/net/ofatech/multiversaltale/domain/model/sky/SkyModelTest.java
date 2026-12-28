package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class SkyModelTest {

    private static final double FOUR_HUNDRED_YEARS = 146_097;

    /** From the shipped sheets; PlaceFilesTest checks them. */
    private static final Optional<EclipseLimits> LIMITS =
            Optional.of(new EclipseLimits(1.4737944537, 0.9457743028, 0.4276362501, 5.145, 0.2666, 0.259));

    private final SkyModel five = model(Month.FIVE, EclipseRate.OFTEN);

    @ParameterizedTest
    @CsvSource({
        "2001-01-01T00:00, spring, spring",
        "2001-04-02T05:59, spring, spring",
        "2001-04-02T06:01, summer, summer",
        "2001-07-02T11:59, summer, summer",
        "2001-07-02T12:01, autumn, autumn",
        "2001-10-01T17:59, autumn, autumn",
        "2001-10-01T18:01, winter, winter",
        "2001-12-31T23:59, winter, winter",
        "2004-04-01T11:59, spring, spring",
        "2004-04-01T12:01, summer, summer",
        "2004-07-01T23:59, summer, summer",
        "2004-07-02T00:01, autumn, autumn",
        "2004-10-01T11:59, autumn, autumn",
        "2004-10-01T12:01, winter, winter",
        "2004-12-31T23:59, winter, winter",
        "2005-01-01T00:00, spring, spring"
    })
    void theSeasonsChangeByTheDateInNormalAndLeapYears(LocalDateTime time, String same, String season) {
        SeasonSet four = new SeasonSet(
                "test:four",
                Stream.of("spring", "summer", "autumn", "winter")
                        .map(id -> new Season(id, id, 1, 1))
                        .toList());

        assertThat(four.at(five.yearPart(SkyModel.days(time))).season().id()).isEqualTo(season);
    }

    @ParameterizedTest
    @CsvSource({"8", "364"})
    void theShortestAndTheLongestShortYearRunWithTheLongMonth(int days) {
        SkyModel model =
                new SkyModel(new SkyRules(Month.TWENTY_NINE, true, OptionalInt.of(days), EclipseRate.REAL), LIMITS);

        assertThat(model.yearPart(days)).isZero();
        assertThat(model.yearPart(days * 1.5)).isEqualTo(0.5);
    }

    @Test
    void aShortYearThatNeverBringsTheMoonToTheLineHasNoLongestWait() {
        SkyModel model =
                new SkyModel(new SkyRules(Month.TWENTY_NINE, true, OptionalInt.of(29), EclipseRate.REAL), LIMITS);

        assertThat(model.longestWait(EclipseKind.SOLAR)).isEmpty();
        assertThat(model.nextEclipse(EclipseKind.SOLAR, 0)).isEmpty();
    }

    @Test
    void theShareOfTheSunThatIsHiddenGrowsToTheMiddleAndNeverMoreThanTheMoonCovers() {
        Eclipse next = five.nextEclipse(EclipseKind.SOLAR, 0).orElseThrow();
        double quarter = (next.middle() - next.start()) / 2;

        assertThat(five.sunCovered(next.start() - 0.001)).isZero();
        assertThat(five.sunCovered(next.start())).isLessThan(0.001);
        assertThat(five.sunCovered(next.middle() - quarter)).isBetween(0.0, five.sunCovered(next.middle()));
        // The Moon looks a little smaller than the Sun here, so a ring is left.
        assertThat(five.sunCovered(next.middle())).isBetween(0.0, 0.259 * 0.259 / (0.2666 * 0.2666));
        assertThat(five.sunCovered(next.end())).isZero();
    }

    @Test
    void aSkyWithABodyInsideAnotherCoversNothing() {
        SkyModel broken = new SkyModel(
                new SkyRules(Month.FIVE, false, OptionalInt.empty(), EclipseRate.OFTEN),
                Optional.of(new EclipseLimits(Double.NaN, Double.NaN, Double.NaN, 5.145, 0.2666, Double.NaN)));

        assertThat(broken.centralSunCovered(0.5)).isZero();
    }

    @Test
    void theLongestWaitIsWorkedOutOnce() {
        assertThat(five.longestWait(EclipseKind.SOLAR)).isSameAs(five.longestWait(EclipseKind.SOLAR));
    }

    @Test
    void timeIsCountedFromTheFirstMidnight() {
        assertThat(SkyModel.days(LocalDateTime.of(1, 1, 1, 0, 0))).isZero();
        assertThat(SkyModel.days(LocalDateTime.of(1, 1, 2, 12, 0))).isEqualTo(1.5);
        assertThat(SkyModel.days(LocalDateTime.of(5, 1, 1, 0, 0))).isEqualTo(4 * 365 + 1);
    }

    /** The lengths docs/api.md names. */
    @ParameterizedTest
    @CsvSource({"SOLAR, '10 15 20 25 30 40'", "LUNAR, '15 20 25 30 35 40 50 60 70'"})
    void theseShortYearsWaitThousandsOfDaysForAnEclipse(EclipseKind kind, String lengths) {
        List<Integer> slow = new ArrayList<>();
        for (int days = 8; days <= 364; days++) {
            SkyRules rules = new SkyRules(Month.FIVE, false, OptionalInt.of(days), EclipseRate.RARE);
            if (new SkyModel(rules, LIMITS).longestWait(kind).orElse(0) >= 1000) {
                slow.add(days);
            }
        }

        assertThat(slow)
                .isEqualTo(Stream.of(lengths.split(" ")).map(Integer::valueOf).toList());
    }

    @Test
    void theNextEclipseIsFoundMoreThan4000DaysAway() {
        SkyModel model = new SkyModel(new SkyRules(Month.FIVE, false, OptionalInt.of(10), EclipseRate.RARE), LIMITS);
        double day = 0;
        double longest = 0;
        while (day < 40_000) {
            Optional<Eclipse> next = model.nextEclipse(EclipseKind.SOLAR, day);
            if (next.isEmpty()) {
                break;
            }
            longest = Math.max(longest, next.get().start() - day);
            day = next.get().start();
        }

        assertThat(longest).isGreaterThan(4000);
    }

    @Test
    void theYearFollowsTheDateWithItsLeapDay() {
        assertThat(five.yearPart(0)).isZero();
        assertThat(five.yearPart(365)).isZero();
        assertThat(five.yearPart(364.99)).isGreaterThan(0.999);
        assertThat(five.yearPart(3 * 365 + 183)).isEqualTo(0.5);
        assertThat(five.yearPart(3 * 365 + 365)).isGreaterThan(0.99);
        assertThat(five.yearPart(4 * 365 + 1)).isZero();
    }

    @Test
    void aShorterYearIsCountedFromTheFirstDay() {
        SkyModel model = new SkyModel(new SkyRules(Month.FIVE, false, OptionalInt.of(18), EclipseRate.OFTEN), LIMITS);

        assertThat(model.yearPart(9)).isEqualTo(0.5);
        assertThat(model.yearPart(18)).isZero();
        assertThat(model.yearPart(4 * 365 + 1 + 9)).isCloseTo(1470 % 18 / 18.0, within(1e-9));
    }

    @ParameterizedTest
    @EnumSource(Month.class)
    void theMoonIsFullInTheFirstNightAndNewHalfAMonthLater(Month month) {
        SkyModel model = model(month);

        assertThat(model.moonAngle(1)).isCloseTo(180, within(1e-6));
        assertThat(Math.cos(Math.toRadians(model.moonAngle(1 + month.days() / 2))))
                .isCloseTo(1, within(1e-9));
        assertThat(model.moonAngle(1 + month.days() * 0.75)).isCloseTo(90, within(1e-6));
    }

    @Test
    void hytalesPicturesAndTheModelAgreeOnTheFullMoonAfterManyLeapYears() {
        for (int night = 1; night <= FOUR_HUNDRED_YEARS; night++) {
            boolean full = Math.abs(five.moonAngle(night) - 180) < 1e-3;
            assertThat(five.drawnPhase(night) == MoonPhase.FULL)
                    .as("night %d", night)
                    .isEqualTo(full);
        }
    }

    @Test
    void hytaleDrawsFivePicturesAndChangesThemAtNoon() {
        assertThat(nights(five, 1, 6))
                .containsExactly(
                        MoonPhase.FULL,
                        MoonPhase.WANING_GIBBOUS,
                        MoonPhase.LAST_QUARTER,
                        MoonPhase.WANING_CRESCENT,
                        MoonPhase.NEW,
                        MoonPhase.FULL);
        assertThat(five.drawnPhase(1.49)).isEqualTo(MoonPhase.FULL);
        assertThat(five.drawnPhase(1.5)).isEqualTo(MoonPhase.WANING_GIBBOUS);
    }

    @Test
    void theLeapDayShowsTheFullMoonTwice() {
        int leapDay = 4 * 365;

        assertThat(five.drawnPhase(leapDay)).isEqualTo(MoonPhase.NEW);
        assertThat(five.drawnPhase(leapDay + 1)).isEqualTo(MoonPhase.FULL);
        assertThat(five.drawnPhase(leapDay + 2)).isEqualTo(MoonPhase.FULL);
        assertThat(five.drawnPhase(leapDay + 3)).isEqualTo(MoonPhase.WANING_GIBBOUS);
    }

    @ParameterizedTest
    @CsvSource({"NINE, 1 1 1 1 2 1 1 1", "TWENTY_NINE, 3 4 4 3 4 3 4 4"})
    void ourPicturesShowAllEightPhases(Month month, String nights) {
        List<Integer> lengths = new ArrayList<>();
        List<MoonPhase> drawn = nights(ours(month), 1, (int) month.days());
        for (int i = 0; i < 8; i++) {
            MoonPhase phase = MoonPhase.values()[(MoonPhase.FULL.ordinal() + i) % 8];
            lengths.add((int) drawn.stream().filter(phase::equals).count());
        }

        assertThat(lengths.stream().map(String::valueOf).toList()).containsExactly(nights.split(" "));
    }

    @Test
    void theFullMoonOfTwentyNineDaysLastsThreeNightsInARow() {
        assertThat(nights(ours(Month.TWENTY_NINE), 28, 33))
                .containsExactly(
                        MoonPhase.WAXING_GIBBOUS,
                        MoonPhase.FULL,
                        MoonPhase.FULL,
                        MoonPhase.FULL,
                        MoonPhase.WANING_GIBBOUS,
                        MoonPhase.WANING_GIBBOUS);
        assertThat(ours(Month.TWENTY_NINE).drawnLight(30)).isEqualTo(1, within(1e-9));
        assertThat(ours(Month.TWENTY_NINE).drawnLight(29)).isBetween(0.98, 0.999);
    }

    @Test
    void theLightBelongsToTheDrawnPicture() {
        assertThat(five.drawnLight(1)).isEqualTo(1, within(1e-9));
        assertThat(five.drawnLight(2)).isCloseTo(0.854, within(0.001));
        assertThat(five.drawnLight(3)).isEqualTo(0.5, within(1e-9));
        assertThat(five.drawnLight(5)).isEqualTo(0, within(1e-9));
        assertThat(ours(Month.NINE).drawnLight(2.3)).isEqualTo(ours(Month.NINE).drawnLight(2));
    }

    @Test
    void growingMeansFromNewToFull() {
        assertThat(MoonPhase.values())
                .filteredOn(MoonPhase::growing)
                .containsExactly(MoonPhase.WAXING_CRESCENT, MoonPhase.FIRST_QUARTER, MoonPhase.WAXING_GIBBOUS);
    }

    @ParameterizedTest
    @CsvSource({
        "0, NEW",
        "22.4, NEW",
        "22.6, WAXING_CRESCENT",
        "180, FULL",
        "202.4, FULL",
        "202.6, WANING_GIBBOUS",
        "337.4, WANING_CRESCENT",
        "337.6, NEW"
    })
    void aPhaseIsNamedAfterTheNearestOfEight(double angle, MoonPhase phase) {
        assertThat(MoonPhase.at(angle)).isEqualTo(phase);
    }

    @Test
    void theNextPhaseStartsAtNoonAndIsNotTheOneNow() {
        assertThat(five.nextPhase(MoonPhase.WANING_GIBBOUS, 1)).hasValue(1.5);
        assertThat(five.nextPhase(MoonPhase.FULL, 1)).hasValue(5.5);
        assertThat(ours(Month.TWENTY_NINE).nextPhase(MoonPhase.FULL, 1)).hasValue(28.5);
        assertThat(ours(Month.TWENTY_NINE).nextPhase(MoonPhase.FULL, 29.5)).hasValue(57.5);
    }

    @Test
    void hytaleNeverDrawsAGrowingMoon() {
        assertThat(five.nextPhase(MoonPhase.FIRST_QUARTER, 1)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "FIVE, OFTEN, SOLAR, 24.33, 16",
        "FIVE, OFTEN, LUNAR, 24.33, 16",
        "FIVE, RARE, SOLAR, 2, 186",
        "FIVE, RARE, LUNAR, 2, 185",
        "NINE, OFTEN, SOLAR, 13.53, 27",
        "NINE, OFTEN, LUNAR, 13.53, 27",
        "TWENTY_NINE, REAL, SOLAR, 2.33, 203",
        "TWENTY_NINE, REAL, LUNAR, 1.51, 377",
        "REAL, REAL, SOLAR, 2.29, 206.7",
        "REAL, REAL, LUNAR, 1.46, 561.1"
    })
    void eclipsesComeAsOftenAsTheDesignSays(
            Month month, EclipseRate rate, EclipseKind kind, double perYear, double longest) {
        SkyModel model = model(month, rate);

        assertThat(eclipses(model, kind, FOUR_HUNDRED_YEARS).size() / 400.0).isCloseTo(perYear, within(0.01));
        assertThat(model.longestWait(kind).orElseThrow()).isCloseTo(longest, within(0.1));
    }

    @ParameterizedTest
    @EnumSource(
            value = Month.class,
            names = {"FIVE", "NINE", "TWENTY_NINE"})
    void onBalancedTheSunGoesDarkAtNoonAndTheMoonAtMidnight(Month month) {
        for (EclipseRate rate : ratesOf(month)) {
            assertThat(eclipses(model(month, rate), EclipseKind.SOLAR, 40_000))
                    .isNotEmpty()
                    .allSatisfy(eclipse -> assertThat(eclipse.middle() % 1).isCloseTo(0.5, within(1e-6)));
            assertThat(eclipses(model(month, rate), EclipseKind.LUNAR, 40_000))
                    .isNotEmpty()
                    .allSatisfy(eclipse -> assertThat(Math.abs(eclipse.middle() - Math.rint(eclipse.middle())))
                            .isLessThan(1e-6));
        }
    }

    @ParameterizedTest
    @CsvSource({
        "FIVE, SOLAR, 59",
        "FIVE, LUNAR, 38",
        "NINE, SOLAR, 106",
        "TWENTY_NINE, SOLAR, 342",
        "TWENTY_NINE, LUNAR, 219"
    })
    void theLongestEclipseLastsAsLongAsTheDesignSays(Month month, EclipseKind kind, double minutes) {
        double longest = eclipses(model(month), kind, 4000).stream()
                .mapToDouble(eclipse -> (eclipse.end() - eclipse.start()) * 1440)
                .max()
                .orElseThrow();

        assertThat(longest).isCloseTo(minutes, within(0.6));
    }

    @Test
    void aLunarEclipseOnTheLeapDayIsNotLongerThanAnyOther() {
        assertThat(eclipses(five, EclipseKind.LUNAR, 40_000))
                .allSatisfy(
                        eclipse -> assertThat(eclipse.end() - eclipse.start()).isLessThan(0.03));
    }

    @Test
    void anEclipseRunsFromItsStartToJustBeforeItsEnd() {
        Eclipse next = five.nextEclipse(EclipseKind.SOLAR, 0).orElseThrow();

        assertThat(next.middle()).isEqualTo(13.5);
        assertThat(five.eclipseAt(EclipseKind.SOLAR, next.start() - 0.001)).isEmpty();
        assertThat(five.eclipseAt(EclipseKind.SOLAR, next.start())).contains(next);
        assertThat(five.eclipseAt(EclipseKind.SOLAR, next.middle())).contains(next);
        assertThat(five.eclipseAt(EclipseKind.SOLAR, next.end())).isEmpty();
        assertThat(five.eclipseAt(EclipseKind.LUNAR, next.middle())).isEmpty();
    }

    @Test
    void theNextEclipseIsNeverTheRunningOne() {
        Eclipse first = five.nextEclipse(EclipseKind.SOLAR, 0).orElseThrow();

        assertThat(five.nextEclipse(EclipseKind.SOLAR, first.start())
                        .orElseThrow()
                        .start())
                .isGreaterThan(first.end());
    }

    @Test
    void rareHidesTheRestOfARunFromNowAndNext() {
        SkyModel rare = model(Month.FIVE, EclipseRate.RARE);
        Eclipse first = rare.nextEclipse(EclipseKind.SOLAR, 0).orElseThrow();
        // The next new moon would be close enough too.
        assertThat(rare.eclipseAt(EclipseKind.SOLAR, first.middle() + 5)).isEmpty();
        assertThat(rare.nextEclipse(EclipseKind.SOLAR, first.middle())
                        .orElseThrow()
                        .middle())
                .isGreaterThan(first.middle() + 150);
    }

    @Test
    void rareKeepsOneEclipseForEachCrossingAndSoSomeMoonsAreTotal() {
        SkyModel rare = model(Month.FIVE, EclipseRate.RARE);
        List<Eclipse> solar = eclipses(rare, EclipseKind.SOLAR, 14_920);
        List<Eclipse> lunar = eclipses(rare, EclipseKind.LUNAR, 14_920);

        // The 82nd solar one is at day 14883.5, so the range ends a little after it.
        assertThat(solar).hasSize(82);
        assertThat(lunar).hasSize(82).anyMatch(Eclipse::total);
        for (List<Eclipse> some : List.of(solar, lunar)) {
            for (int i = 1; i < some.size(); i++) {
                assertThat(some.get(i).middle() - some.get(i - 1).middle()).isGreaterThan(100);
            }
        }
    }

    @Test
    void rareKeepsTheEarlierOfTwoMeetingsAsNearToTheCrossing() {
        // With 64 days a year the new moons at 13.5 and 18.5 are both 2.5 days from the crossing at day 16.
        SkyModel model = new SkyModel(new SkyRules(Month.FIVE, false, OptionalInt.of(64), EclipseRate.RARE), LIMITS);

        assertThat(model.eclipseAt(EclipseKind.SOLAR, 13.5)).isPresent();
        assertThat(model.eclipseAt(EclipseKind.SOLAR, 18.5)).isEmpty();
    }

    @Test
    void rareCountsTheNextCrossingAsANewRunInAVeryShortYear() {
        SkyModel model = new SkyModel(new SkyRules(Month.FIVE, false, OptionalInt.of(11), EclipseRate.RARE), LIMITS);

        assertThat(model.eclipseAt(EclipseKind.SOLAR, 8.5)).isPresent();
        assertThat(model.eclipseAt(EclipseKind.SOLAR, 13.5)).isPresent();
    }

    @Test
    void everyEclipseIsFoundWhileItRuns() {
        for (Month month : Month.values()) {
            SkyModel model = model(month);
            for (EclipseKind kind : EclipseKind.values()) {
                assertThat(eclipses(model, kind, 40_000)).allSatisfy(eclipse -> {
                    assertThat(model.eclipseAt(kind, eclipse.start())).contains(eclipse);
                    assertThat(model.eclipseAt(kind, Math.nextDown(eclipse.end())))
                            .contains(eclipse);
                });
            }
        }
    }

    @Test
    void theMoonStandsStillOnTheLeapDayWithHytalesPictures() {
        int leapDay = 4 * 365;

        assertThat(five.moonAngle(leapDay + 1.75)).isCloseTo(five.moonAngle(leapDay + 1.25), within(1e-6));
        assertThat(ours(Month.NINE).moonAngle(leapDay + 1.75))
                .isNotCloseTo(ours(Month.NINE).moonAngle(leapDay + 1.25), within(1.0));
    }

    @Test
    void theYearDoesNotChangeEclipsesThatComeOften() {
        SkyModel shorter = new SkyModel(new SkyRules(Month.FIVE, false, OptionalInt.of(18), EclipseRate.OFTEN), LIMITS);

        assertThat(eclipses(shorter, EclipseKind.SOLAR, 4000)).isEqualTo(eclipses(five, EclipseKind.SOLAR, 4000));
    }

    @ParameterizedTest
    @EnumSource(Month.class)
    void theMoonsClockHasNoonAtFullMoonAndHalfOfItsDayIsLight(Month month) {
        SkyModel model = model(month);
        double quarter = month.days() / 4;

        assertClock(model.moonClock(1), 1, 12, 0);
        assertClock(model.moonClock(1 + quarter), 1, 19, 12);
        assertClock(model.moonClock(1 + 2 * quarter), 2, 0, 0);
        assertClock(model.moonClock(1 + 3 * quarter), 2, 4, 48);
        assertClock(model.moonClock(1 + 4 * quarter), 2, 12, 0);
        assertClock(model.moonClock(1 + 3.5 * quarter), 2, 8, 24);
        assertClock(model.moonClock(1 + 2.5 * quarter), 2, 2, 24);
    }

    @Test
    void theMoonsClockRunsForwardThroughTheWorldsFirstDay() {
        assertThat(five.moonClock(0)).isEqualTo(LocalDateTime.of(1, 1, 1, 6, 14, 24));
        assertThat(five.moonClock(0.54)).isEqualTo(LocalDateTime.of(1, 1, 1, 9, 21, 1));
        assertClock(five.moonClock(1), 1, 12, 0);

        LocalDateTime before = five.moonClock(0);
        for (int step = 1; step <= 200; step++) {
            LocalDateTime now = five.moonClock(step * 0.01);
            assertThat(Duration.between(before, now))
                    .as("day %s", step * 0.01)
                    .isPositive()
                    .isLessThan(Duration.ofMinutes(5));
            before = now;
        }
    }

    @Test
    void theNewMoonBeforeTheFirstFullMoonIsHalfAMonthEarlier() {
        assertThat(five.time(EclipseKind.SOLAR, -1)).isCloseTo(-1.5, within(1e-9));
    }

    @Test
    void theMoonsNoonIsStillTheFullMoonAfterAHundredLeapYears() {
        for (int night = 1; night <= FOUR_HUNDRED_YEARS; night++) {
            if (five.drawnPhase(night) == MoonPhase.FULL) {
                assertThat(five.moonClock(night).getHour())
                        .as("night %d", night)
                        .isEqualTo(12);
            }
        }
    }

    private static void assertClock(LocalDateTime clock, int day, int hour, int minute) {
        assertThat(Duration.between(LocalDateTime.of(1, 1, day, hour, minute), clock)
                        .abs())
                .isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void withoutKnownSizesThereIsAMoonButNoEclipse() {
        SkyModel model =
                new SkyModel(new SkyRules(Month.FIVE, false, OptionalInt.empty(), EclipseRate.OFTEN), Optional.empty());

        assertThat(model.drawnPhase(1)).isEqualTo(MoonPhase.FULL);
        assertThat(model.eclipseAt(EclipseKind.SOLAR, 13.5)).isEmpty();
        assertThat(model.nextEclipse(EclipseKind.SOLAR, 0)).isEmpty();
        assertThat(model.longestWait(EclipseKind.SOLAR)).isEmpty();
    }

    @Test
    void aShortYearThatHasEclipsesAlwaysShowsTheNextOne() {
        for (EclipseRate rate : ratesOf(Month.FIVE)) {
            for (int year = 8; year <= 364; year++) {
                SkyModel short_ = new SkyModel(new SkyRules(Month.FIVE, false, OptionalInt.of(year), rate), LIMITS);
                for (EclipseKind kind : EclipseKind.values()) {
                    assertThat(short_.longestWait(kind).orElse(0))
                            .as("%s %s, a year of %d days", rate, kind, year)
                            .isLessThanOrEqualTo(SkyModel.HORIZON);
                }
            }
        }
    }

    @Test
    void aLunarEclipseSaysWhetherTheWholeMoonIsDark() {
        assertThat(eclipses(model(Month.REAL, EclipseRate.REAL), EclipseKind.LUNAR, FOUR_HUNDRED_YEARS).stream()
                                .filter(Eclipse::total)
                                .count()
                        / 400.0)
                .isCloseTo(0.66, within(0.01));
        assertThat(eclipses(five, EclipseKind.SOLAR, 4000)).noneMatch(Eclipse::total);
    }

    private static SkyModel model(Month month, EclipseRate rate) {
        return new SkyModel(new SkyRules(month, month != Month.FIVE, OptionalInt.empty(), rate), LIMITS);
    }

    private static List<EclipseRate> ratesOf(Month month) {
        return switch (month) {
            case FIVE -> List.of(EclipseRate.OFTEN, EclipseRate.RARE);
            case NINE -> List.of(EclipseRate.OFTEN);
            case TWENTY_NINE, REAL -> List.of(EclipseRate.REAL);
        };
    }

    /** With the eclipses that a setting gives this month. */
    private static SkyModel model(Month month) {
        return model(month, ratesOf(month).getFirst());
    }

    private static SkyModel ours(Month month) {
        return model(month);
    }

    private static List<MoonPhase> nights(SkyModel model, int first, int last) {
        List<MoonPhase> phases = new ArrayList<>();
        for (int night = first; night <= last; night++) {
            phases.add(model.drawnPhase(night));
        }
        return phases;
    }

    private static List<Eclipse> eclipses(SkyModel model, EclipseKind kind, double until) {
        List<Eclipse> found = new ArrayList<>();
        Optional<Eclipse> next = model.nextEclipse(kind, 0);
        while (next.isPresent() && next.get().middle() < until) {
            found.add(next.get());
            next = model.nextEclipse(kind, next.get().middle());
        }
        return found;
    }
}
