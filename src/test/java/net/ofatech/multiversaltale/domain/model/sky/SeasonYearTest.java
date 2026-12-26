package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class SeasonYearTest {

    private static final SeasonSet FOUR = new SeasonSet(
            "test:four",
            List.of(season("spring", 1.5), season("summer", 1), season("autumn", 1), season("winter", 0.5)));

    private final SeasonYear byDate = SeasonYear.of(FOUR, OptionalInt.empty());

    private static Season season(String id, double crops) {
        return new Season(id, "test." + id, 1, crops);
    }

    /** The day number of noon on a date. */
    private static double noon(int year, int month, int day) {
        return SkyModel.days(LocalDate.of(year, month, day).atTime(12, 0));
    }

    private String at(SeasonYear calendar, double day) {
        return calendar.at(day).season().id();
    }

    @Test
    void theFirstAndLastDayOfEachSeasonByDate() {
        // 365 days: the quarters are days 1 to 92, 93 to 183, 184 to 274 and 275 to 365.
        for (int[] each : new int[][] {{1, 92}, {93, 183}, {184, 274}, {275, 365}}) {
            String first = at(byDate, noon(1, 1, 1) + each[0] - 1);
            assertThat(at(byDate, noon(1, 1, 1) + each[1] - 1)).isEqualTo(first);
            assertThat(at(byDate, noon(1, 1, 1) + each[1])).isNotEqualTo(first);
        }
        assertThat(at(byDate, 0.0)).isEqualTo("spring");
        assertThat(at(byDate, noon(1, 12, 31))).isEqualTo("winter");
        assertThat(at(byDate, noon(2, 1, 1))).isEqualTo("spring");
        // A leap year: 366 days, spring is days 1 to 92.
        assertThat(at(byDate, noon(4, 4, 1))).isEqualTo("spring");
        assertThat(at(byDate, noon(4, 4, 2))).isEqualTo("summer");
        assertThat(at(byDate, noon(4, 12, 31))).isEqualTo("winter");
    }

    @Test
    void aShortYearIsCountedFromTheFirstDayOfTheWorld() {
        SeasonYear eight = SeasonYear.of(FOUR, OptionalInt.of(8));

        assertThat(eight.at(1.5)).isEqualTo(new SeasonYear.Span(season("spring", 1.5), 0, 2));
        assertThat(at(eight, 2.0)).isEqualTo("summer");
        assertThat(at(eight, 7.9)).isEqualTo("winter");
        assertThat(at(eight, 8.0)).isEqualTo("spring");
    }

    @Test
    void aDayTellsItsNumberInTheYearAndTheNumberOfTheYear() {
        SeasonYear year = SeasonYear.of(FOUR, OptionalInt.of(10));

        assertThat(year.dayOfYear(0)).isEqualTo(1);
        assertThat(year.number(0)).isEqualTo(1);
        assertThat(year.dayOfYear(29)).isEqualTo(10);
        assertThat(year.number(29)).isEqualTo(3);
    }

    @Test
    void yearsByDateHaveTheirOwnLengths() {
        assertThat(byDate.dayOfYear(364)).isEqualTo(365);
        assertThat(byDate.number(364)).isEqualTo(1);
        assertThat(byDate.dayOfYear(365)).isEqualTo(1);
        assertThat(byDate.number(365)).isEqualTo(2);
    }

    @Test
    void cropsAverageTheSeasonsThatReallyPassed() {
        SeasonYear eight = SeasonYear.of(FOUR, OptionalInt.of(8));

        assertThat(eight.crops(0.5, 1.5)).isCloseTo(1.5, within(1e-9));
        assertThat(eight.crops(1.0, 3.0)).isCloseTo(1.25, within(1e-9));
        assertThat(eight.crops(0, 8)).isCloseTo(1, within(1e-9));
        assertThat(eight.crops(0, 80)).isCloseTo(1, within(1e-9));
        assertThat(byDate.crops(noon(1, 1, 1), noon(11, 1, 1))).isCloseTo(1, within(0.002));
    }

    @Test
    void aTimeThatIsNotBeforeNowCountsAsNow() {
        SeasonYear eight = SeasonYear.of(FOUR, OptionalInt.of(8));

        assertThat(eight.crops(7, 7)).isCloseTo(0.5, within(1e-9));
        assertThat(eight.crops(100, 1)).isCloseTo(1.5, within(1e-9));
    }

    @Test
    void aWrittenCalendarHasItsOwnDaysAndTakesCropNumbersByName() {
        SeasonYear written = SeasonYear.written(
                List.of(new CalendarSeason("Winter", 10), new CalendarSeason("Harvest Time", 30)), Optional.of(FOUR));

        assertThat(written.at(9.9).season().crops()).isEqualTo(0.5);
        assertThat(written.at(10.0))
                .isEqualTo(new SeasonYear.Span(new Season("harvest_time", "Harvest Time", 30, 1), 10, 40));
        assertThat(written.at(40.0).season().name()).isEqualTo("Winter");
        assertThat(written.crops(0, 40)).isCloseTo((10 * 0.5 + 30) / 40, within(1e-9));
        assertThat(written.set()).isEqualTo("multiversaltale:written_calendar");
    }

    @Test
    void aLongGapIsSummedWithoutWalkingForEver() {
        assertThat(SeasonYear.of(FOUR, OptionalInt.of(8)).crops(0, 1e12)).isCloseTo(1, within(0.01));
    }

    /** The average the slow way, one day at a time. */
    private static double byDays(SeasonYear calendar, double from, double to) {
        double sum = 0;
        for (double day = from; day < to; ) {
            double next = Math.min(to, Math.floor(day) + 1);
            sum += calendar.at(day).season().crops() * (next - day);
            day = next;
        }
        return sum / (to - from);
    }

    @Test
    void theAverageOverManyYearsIsThatOfEveryDay() {
        List<SeasonYear> calendars = List.of(
                byDate,
                SeasonYear.of(FOUR, OptionalInt.of(9)),
                SeasonYear.written(
                        List.of(new CalendarSeason("spring", 3), new CalendarSeason("winter", 7)), Optional.of(FOUR)));
        double[][] ranges = {
            {0.25, 1000.75}, {-1500.5, 2.25}, {-3, -1}, {700_000.5, 704_000.5}, {364.5, 1461.5}, {-0.5, 0.5}
        };
        for (SeasonYear calendar : calendars) {
            for (double[] range : ranges) {
                assertThat(calendar.crops(range[0], range[1]))
                        .isCloseTo(byDays(calendar, range[0], range[1]), within(1e-9));
            }
        }
    }

    @Test
    void manyLongAbsencesAreCheapWithOneDaySeasons() {
        SeasonYear calendar =
                SeasonYear.written(List.of(new CalendarSeason("a", 1), new CalendarSeason("b", 1)), Optional.empty());

        for (int i = 0; i < 300_000; i++) {
            assertThat(calendar.crops(i, i + 1_000_000)).isEqualTo(1);
        }
    }

    @Test
    void aCalendarWithoutASingleDayIsRefused() {
        assertThatThrownBy(() -> SeasonYear.written(List.of(), Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CalendarSeason("a", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CalendarSeason("a", -1)).isInstanceOf(IllegalArgumentException.class);
    }
}
