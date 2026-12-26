package net.ofatech.multiversaltale.domain.model.sky;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongFunction;

/** Which season every day of a world falls in. A season starts and ends at midnight. */
public final class SeasonYear {

    private static final String WRITTEN = "multiversaltale:written_calendar";
    private static final LocalDate FIRST_DAY = LocalDate.of(1, 1, 1);
    private static final double LONGEST_GAP = 146_097;

    /** @param end the first day that is no longer part of it */
    public record Span(Season season, long start, long end) {}

    private final String set;
    private final LongFunction<Span> spans;
    /** Days of every year, or 0 for years by date, which are of two lengths. */
    private final long period;

    private final Map<Long, Double> yearSums = new ConcurrentHashMap<>();

    private SeasonYear(String set, LongFunction<Span> spans, long period) {
        this.set = set;
        this.spans = spans;
        this.period = period;
    }

    /** Hytale's own year by date, or a short year counted from the first day of the world. */
    public static SeasonYear of(SeasonSet set, OptionalInt shortYear) {
        return new SeasonYear(
                set.id(),
                day -> {
                    long start;
                    int length;
                    if (shortYear.isPresent()) {
                        length = shortYear.getAsInt();
                        start = Math.floorDiv(day, length) * length;
                    } else {
                        LocalDate date = FIRST_DAY.plusDays(day);
                        length = date.lengthOfYear();
                        start = day - (date.getDayOfYear() - 1);
                    }
                    SeasonSet.Current now = set.at((double) (day - start) / length);
                    return new Span(
                            now.season(),
                            start + (long) Math.ceil(now.start() * length),
                            start + (long) Math.ceil(now.end() * length));
                },
                shortYear.orElse(0));
    }

    /** A calendar another mod wrote, from day 0 of the world. A name our set knows too gives the crop number. */
    public static SeasonYear written(List<CalendarSeason> calendar, Optional<SeasonSet> crops) {
        List<CalendarSeason> entries = List.copyOf(calendar);
        Check.that(!entries.isEmpty(), "a calendar needs at least one season");
        List<Season> seasons = entries.stream()
                .map(entry -> {
                    String id = entry.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
                    double number = crops.stream()
                            .flatMap(set -> set.seasons().stream())
                            .filter(season -> season.id().equals(id))
                            .mapToDouble(Season::crops)
                            .findFirst()
                            .orElse(1);
                    return new Season(id, entry.name(), entry.days(), number);
                })
                .toList();
        long year = entries.stream().mapToLong(CalendarSeason::days).sum();
        return new SeasonYear(
                WRITTEN,
                day -> {
                    long start = Math.floorDiv(day, year) * year;
                    int index = 0;
                    while (day >= start + entries.get(index).days()) {
                        start += entries.get(index++).days();
                    }
                    return new Span(
                            seasons.get(index),
                            start,
                            start + entries.get(index).days());
                },
                year);
    }

    public String set() {
        return set;
    }

    public Span at(double day) {
        return spans.apply((long) Math.floor(day));
    }

    /** Which day of its year this is, from 1. */
    public int dayOfYear(long day) {
        return period > 0
                ? (int) Math.floorMod(day, period) + 1
                : FIRST_DAY.plusDays(day).getDayOfYear();
    }

    /** The number of the year this day is in, from 1. */
    public long number(long day) {
        return period > 0
                ? Math.floorDiv(day, period) + 1
                : FIRST_DAY.plusDays(day).getYear();
    }

    /** The crop number over the time from one moment to another; that of {@code to} when no time lies between. */
    public double crops(double from, double to) {
        if (!(from < to)) {
            return at(to).season().crops();
        }
        double start = Math.max(from, to - LONGEST_GAP);
        double sum = 0;
        for (double day = start; day < to; ) {
            long length = wholeYearFrom(day);
            if (length > 0 && day + length <= to) {
                long first = (long) day;
                // Every year of one length counts the same, whether the calendar or the date made it.
                sum += yearSums.computeIfAbsent(length, unused -> sum(first, first + length));
                // Years of one length are all taken in one step.
                double years = period > 0 ? Math.floor((to - day) / length) : 1;
                sum += (years - 1) * yearSums.get(length);
                day += years * length;
            } else {
                double end = Math.min(to, nextSeason(day));
                sum += at(day).season().crops() * (end - day);
                day = end;
            }
        }
        return sum / (to - start);
    }

    /** The length of a whole year that can be taken from {@code day} at once, or 0. */
    private long wholeYearFrom(double day) {
        if (day != Math.floor(day)) {
            return 0;
        }
        if (period > 0) {
            // Any stretch of one period counts the same as any other.
            return period;
        }
        LocalDate date = FIRST_DAY.plusDays((long) day);
        return date.getDayOfYear() == 1 ? date.lengthOfYear() : 0;
    }

    /** Always at least the next midnight, so a walk over the days moves forward. */
    private double nextSeason(double day) {
        return Math.max(at(day).end(), Math.floor(day) + 1);
    }

    private double sum(long from, long to) {
        double sum = 0;
        for (double day = from; day < to; ) {
            double end = Math.min(to, nextSeason(day));
            sum += at(day).season().crops() * (end - day);
            day = end;
        }
        return sum;
    }
}
