package net.ofatech.multiversaltale.domain.model.sky;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the Sun, the Earth and the Moon are. All of it follows from the time alone, given in days since the first midnight of the
 * world, so nothing can drift.
 */
public final class SkyModel {

    /** How far {@link #nextEclipse} looks, in days. */
    public static final int HORIZON = 8000;

    private static final long FIRST_DAY = LocalDate.of(1, 1, 1).toEpochDay();
    private static final double SECONDS_PER_DAY = 86_400;
    /** Degrees; distances closer than this are a tie. */
    private static final double SAME = 1e-9;

    private static final double FOUR_HUNDRED_YEARS = 146_097;

    /** Hytale draws one a night and starts again every new year. */
    private static final List<MoonPhase> HYTALES_PICTURES = List.of(
            MoonPhase.FULL, MoonPhase.WANING_GIBBOUS, MoonPhase.LAST_QUARTER, MoonPhase.WANING_CRESCENT, MoonPhase.NEW);

    private final SkyRules rules;
    private final Optional<EclipseLimits> limits;
    private final Map<EclipseKind, OptionalDouble> waits = new ConcurrentHashMap<>();

    /** @param limits without them there are no eclipses */
    public SkyModel(SkyRules rules, Optional<EclipseLimits> limits) {
        this.rules = rules;
        this.limits = limits;
    }

    public static double days(LocalDateTime time) {
        return time.toLocalDate().toEpochDay() - FIRST_DAY + time.toLocalTime().toSecondOfDay() / SECONDS_PER_DAY;
    }

    /** The other way round from {@link #days}. */
    public static LocalDateTime time(double day) {
        return LocalDate.ofEpochDay(FIRST_DAY).atStartOfDay().plusSeconds(Math.round(day * SECONDS_PER_DAY));
    }

    /** How much of the year is over, from 0 to just below 1. */
    public double yearPart(double day) {
        double years = years(day);
        return years - Math.floor(years);
    }

    /** Degrees past new moon, from 0 to just below 360. */
    public double moonAngle(double day) {
        double months = moonDays(day) / rules.month().days() + 0.5;
        return 360 * (months - Math.floor(months));
    }

    /** The time on the side of the Moon that faces the Earth. One day there is one month, with noon at full moon. */
    public LocalDateTime moonClock(double day) {
        double solar = moonDays(day) / rules.month().days() + 0.5;
        double whole = Math.floor(solar);
        double part = solar - whole;
        // Hytale's sun rises at 0.2 and sets at 0.8 of its clock, the Moon's after a quarter and three quarters.
        double clock = part < 0.25 ? part * 0.8 : part < 0.75 ? 0.2 + (part - 0.25) * 1.2 : 0.8 + (part - 0.75) * 0.8;
        return LocalDate.ofEpochDay(FIRST_DAY)
                .atStartOfDay()
                .plusSeconds(Math.round((whole + clock) * SECONDS_PER_DAY));
    }

    /** What the picture in the sky shows. It changes at noon. */
    public MoonPhase drawnPhase(double day) {
        long midnight = nearestMidnight(day);
        return rules.ownPictures()
                ? MoonPhase.at(moonAngle(midnight))
                : HYTALES_PICTURES.get((date(midnight - 1).getDayOfYear() - 1) % HYTALES_PICTURES.size());
    }

    /**
     * The true phase of the next five nights, by the place among Hytale's five pictures that is drawn that night. Where
     * two nights share a place, the nearer one wins.
     */
    public Map<Integer, MoonPhase> pictures(double day) {
        long tonight = nearestMidnight(day);
        Map<Integer, MoonPhase> bySlot = new HashMap<>();
        for (int night = 0; bySlot.size() < HYTALES_PICTURES.size(); night++) {
            long midnight = tonight + night;
            int slot = (date(midnight - 1).getDayOfYear() - 1) % HYTALES_PICTURES.size();
            bySlot.putIfAbsent(slot, MoonPhase.at(moonAngle(midnight)));
        }
        return Map.copyOf(bySlot);
    }

    /** How much of the drawn moon is lit, from 0 to 1. */
    public double drawnLight(double day) {
        double angle = rules.ownPictures()
                ? moonAngle(nearestMidnight(day))
                : drawnPhase(day).angle();
        return (1 - Math.cos(Math.toRadians(angle))) / 2;
    }

    /** When this phase starts to be drawn after the given time; empty if players never see it. */
    public OptionalDouble nextPhase(MoonPhase phase, double day) {
        long tonight = nearestMidnight(day);
        for (long night = tonight + 1;
                night <= tonight + 2 * Math.ceil(rules.month().days());
                night++) {
            if (drawnPhase(night) == phase && drawnPhase(night - 1) != phase) {
                return OptionalDouble.of(night - 0.5);
            }
        }
        return OptionalDouble.empty();
    }

    public Optional<Eclipse> eclipseAt(EclipseKind kind, double day) {
        return eclipse(kind, nearestMeeting(kind, day)).filter(found -> found.start() <= day && day < found.end());
    }

    /** Share of the Sun's disc the Moon hides, from 0 to 1, at the place on Earth that sees the most of it. */
    public double sunCovered(double day) {
        Optional<Eclipse> found = eclipseAt(EclipseKind.SOLAR, day);
        if (found.isEmpty()) {
            return 0;
        }
        EclipseLimits known = limits.orElseThrow();
        Eclipse now = found.get();
        double away = distance(EclipseKind.SOLAR, nearestMeeting(EclipseKind.SOLAR, day));
        double along = (day - now.middle())
                / (now.end() - now.middle())
                * Math.sqrt(known.solar() * known.solar() - away * away);
        return covered(known, Math.hypot(away, along));
    }

    /** The share an eclipse right on the line hides, {@code part} of the way from its start (0) to its end (1). */
    public double centralSunCovered(double part) {
        return limits.map(known -> covered(known, Math.abs(2 * part - 1) * known.solar()))
                .orElse(0.0);
    }

    private static double covered(EclipseLimits known, double fromLine) {
        // The limit is where the two discs first touch for that place, so the rest of it is what standing there gains.
        double gained = known.solar() - known.sun() - known.moon();
        return overlap(known.sun(), known.moon(), Math.max(0, fromLine - gained));
    }

    /** Share of the first disc under the second, their middles this far apart. */
    private static double overlap(double first, double second, double apart) {
        if (apart >= first + second) {
            return 0;
        }
        if (apart <= Math.abs(first - second)) {
            return Math.min(1, second * second / (first * first));
        }
        double one = Math.acos((apart * apart + first * first - second * second) / (2 * apart * first));
        double two = Math.acos((apart * apart + second * second - first * first) / (2 * apart * second));
        double lens = first * first * (one - Math.sin(2 * one) / 2) + second * second * (two - Math.sin(2 * two) / 2);
        return lens / (Math.PI * first * first);
    }

    /** The next one that has not begun; empty if there is none within {@link #HORIZON}. */
    public Optional<Eclipse> nextEclipse(EclipseKind kind, double day) {
        for (long meeting = nearestMeeting(kind, day); time(kind, meeting) <= day + HORIZON; meeting++) {
            Optional<Eclipse> eclipse = eclipse(kind, meeting).filter(found -> found.start() > day);
            if (eclipse.isPresent()) {
                return eclipse;
            }
        }
        return Optional.empty();
    }

    public SkyRules rules() {
        return rules;
    }

    /** The most days between two of them in 400 years; empty if there are never two. */
    public OptionalDouble longestWait(EclipseKind kind) {
        return waits.computeIfAbsent(kind, this::workOutLongestWait);
    }

    private OptionalDouble workOutLongestWait(EclipseKind kind) {
        double longest = 0;
        double last = Double.NaN;
        for (long meeting = 0; time(kind, meeting) < FOUR_HUNDRED_YEARS; meeting++) {
            if (comes(kind, meeting)) {
                double now = time(kind, meeting);
                longest = Double.isNaN(last) ? longest : Math.max(longest, now - last);
                last = now;
            }
        }
        return longest > 0 ? OptionalDouble.of(longest) : OptionalDouble.empty();
    }

    /** @param meeting which new moon or full moon, counted from the first night's full moon */
    Optional<Eclipse> eclipse(EclipseKind kind, long meeting) {
        if (!comes(kind, meeting)) {
            return Optional.empty();
        }
        double away = distance(kind, meeting);
        double half = Math.sqrt(limit(kind) * limit(kind) - away * away)
                / 360
                * rules.month().days();
        double middle = time(kind, meeting);
        return Optional.of(new Eclipse(
                kind,
                middle - half,
                middle,
                middle + half,
                kind == EclipseKind.LUNAR && away < limits.orElseThrow().total()));
    }

    /** When rare, only the meeting nearest each crossing counts; of two as near, the earlier one. */
    private boolean comes(EclipseKind kind, long meeting) {
        return isClose(kind, meeting)
                && !(rules.eclipses() == EclipseRate.RARE
                        && (isAsNear(kind, meeting - 1, meeting, SAME) || isAsNear(kind, meeting + 1, meeting, -SAME)));
    }

    private boolean isAsNear(EclipseKind kind, long other, long meeting, double leeway) {
        return crossing(kind, other) == crossing(kind, meeting)
                && distance(kind, other) < distance(kind, meeting) + leeway;
    }

    private boolean isClose(EclipseKind kind, long meeting) {
        return limits.isPresent() && distance(kind, meeting) < limit(kind);
    }

    private double limit(EclipseKind kind) {
        EclipseLimits known = limits.orElseThrow();
        return kind == EclipseKind.SOLAR ? known.solar() : known.lunar();
    }

    /** Degrees between the Moon and the line through Sun and Earth. */
    private double distance(EclipseKind kind, long meeting) {
        double height = Math.sin(Math.toRadians(limits.orElseThrow().tilt()))
                * Math.sin(Math.toRadians(fromCrossing(kind, meeting)));
        return Math.abs(Math.toDegrees(Math.asin(height)));
    }

    /** Which of the two crossings of each year is the nearest. */
    private long crossing(EclipseKind kind, long meeting) {
        return Math.round(fromCrossing(kind, meeting) / 180);
    }

    /** Degrees from the line where the Moon's orbit crosses the Earth's. */
    private double fromCrossing(EclipseKind kind, long meeting) {
        return rules.eclipses() == EclipseRate.OFTEN
                ? 120 * (meeting + offset(kind)) - 120
                : 360 * years(time(kind, meeting)) - 90;
    }

    private static double offset(EclipseKind kind) {
        return kind == EclipseKind.SOLAR ? 0.5 : 0;
    }

    long nearestMeeting(EclipseKind kind, double day) {
        return Math.round(moonDays(day) / rules.month().days() - offset(kind));
    }

    double time(EclipseKind kind, long meeting) {
        double days = (meeting + offset(kind)) * rules.month().days();
        if (!waitsOnLeapDays()) {
            return days + 1;
        }
        int year = (int) Math.floor(days / 365);
        return LocalDate.of(year + 1, 1, 1).toEpochDay() - FIRST_DAY + days - 365.0 * year + 1;
    }

    /** Days the Moon has moved since the first full moon, which is at the midnight after day 1. */
    private double moonDays(double day) {
        double days = day - 1;
        if (!waitsOnLeapDays()) {
            return days;
        }
        LocalDate date = date(days);
        double ofYear = date.getDayOfYear() - 1 + days - Math.floor(days);
        return 365.0 * (date.getYear() - 1) + Math.min(ofYear, 365);
    }

    /** Hytale's pictures start again every new year, so the 366th day must not count. */
    private boolean waitsOnLeapDays() {
        return rules.month() == Month.FIVE;
    }

    private double years(double day) {
        if (rules.shortYear().isPresent()) {
            return day / rules.shortYear().getAsInt();
        }
        LocalDate date = date(day);
        return date.getYear() - 1 + (date.getDayOfYear() - 1 + day - Math.floor(day)) / date.lengthOfYear();
    }

    private static LocalDate date(double day) {
        return LocalDate.ofEpochDay(FIRST_DAY + (long) Math.floor(day));
    }

    public static long nearestMidnight(double day) {
        return (long) Math.floor(day + 0.5);
    }
}
