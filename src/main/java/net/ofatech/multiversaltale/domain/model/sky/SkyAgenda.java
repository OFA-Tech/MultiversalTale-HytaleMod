package net.ofatech.multiversaltale.domain.model.sky;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Which events the orbits bring to each place, and when. Times are in days of the main world. What somebody starts or stops by
 * hand is not known here.
 */
public final class SkyAgenda {

    /** Hytale's sun is down from 0.8 of one day to 0.2 of the next. */
    private static final double HALF_NIGHT = 0.2;

    public record Occurrence(SkyEvent event, double start, double end) {}

    private final SkyModel model;
    private final List<SkyEvent> events;
    private final long seed;

    private static final Set<String> RED = Set.of("MT_Lunar_Eclipse", "MT_Moon_Eclipse");

    public SkyAgenda(SkyModel model, List<SkyEvent> events, long seed) {
        this.model = model;
        this.events = List.copyOf(events);
        this.seed = seed;
    }

    /** What runs in a place at this time, the one that is shown first. */
    public List<Occurrence> running(String place, double day) {
        List<Occurrence> running = new ArrayList<>();
        for (SkyEvent event : events) {
            if (!event.places().contains(place) || event.when() == SkyMoment.NEVER) {
                continue;
            }
            double longest = Math.max(1, event.minutes() / 1440.0);
            // Newest first, so one that is longer than the way to the next shows once.
            long first = nearest(event.when(), day - longest) - 1;
            for (long moment = nearest(event.when(), day); moment >= first; moment--) {
                Optional<Occurrence> found =
                        occurrence(event, moment).filter(one -> one.start() <= day && day < one.end());
                if (found.isPresent()) {
                    running.add(found.get());
                    break;
                }
            }
        }
        running.sort(Comparator.comparing(Occurrence::event, SkyEvent.WINNER_FIRST));
        return running;
    }

    /** The next time it begins; empty if it does not within {@link SkyModel#HORIZON}. */
    public Optional<Occurrence> next(String place, String id, double day) {
        return events.stream()
                .filter(event -> event.id().equals(id) && event.places().contains(place))
                .filter(event -> event.when() != SkyMoment.NEVER)
                .findFirst()
                .flatMap(event -> next(event, day));
    }

    boolean has(String id) {
        return event(id).isPresent();
    }

    Optional<SkyEvent> event(String id) {
        return events.stream().filter(event -> event.id().equals(id)).findFirst();
    }

    /** How long one started by hand lasts: as long as a natural one. */
    double length(SkyEvent event, double day) {
        if (event.minutes() > 0) {
            return event.minutes() / 1440.0;
        }
        if (ofEclipses(event.when())) {
            long first = nearest(event.when(), day);
            // Far enough for the longest wait; a year so short that there is none gets the length of a night.
            for (long moment = first; about(event.when(), moment) <= day + SkyModel.HORIZON; moment++) {
                Optional<Eclipse> eclipse = model.eclipse(kind(event.when()), moment);
                if (eclipse.isPresent()) {
                    return eclipse.get().end() - eclipse.get().start();
                }
            }
        }
        return 2 * HALF_NIGHT;
    }

    private Optional<Occurrence> next(SkyEvent event, double day) {
        double horizon = day + SkyModel.HORIZON;
        for (long moment = nearest(event.when(), day) - 1; about(event.when(), moment) <= horizon + 1; moment++) {
            Optional<Occurrence> found =
                    occurrence(event, moment).filter(next -> next.start() > day && next.start() <= horizon);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    /** @param moment a night, or a new or full moon, as {@link #nearest} counts them */
    private Optional<Occurrence> occurrence(SkyEvent event, long moment) {
        double start;
        double end;
        long night;
        boolean partly = false;
        if (ofEclipses(event.when())) {
            Optional<Eclipse> eclipse = model.eclipse(kind(event.when()), moment);
            if (eclipse.isEmpty()) {
                return Optional.empty();
            }
            start = eclipse.get().start();
            end = eclipse.get().end();
            partly = event.when() == SkyMoment.LUNAR_ECLIPSE && !eclipse.get().total();
            night = SkyModel.nearestMidnight(eclipse.get().middle());
        } else if (event.when() == SkyMoment.ANY_TIME) {
            night = moment;
            start = moment + event.timeOfDay(seed, moment);
            end = start + 2 * HALF_NIGHT;
        } else {
            night = event.when() == SkyMoment.NIGHT
                    ? moment
                    : SkyModel.nearestMidnight(model.time(kind(event.when()), moment));
            start = night - HALF_NIGHT;
            end = night + HALF_NIGHT;
        }
        if (!event.comes(seed, night)) {
            return Optional.empty();
        }
        return Optional.of(new Occurrence(
                partly ? dimmed(event) : event, start, event.minutes() > 0 ? start + event.minutes() / 1440.0 : end));
    }

    /** Our red moon is for a total eclipse. A weather someone else chose stays. */
    private static SkyEvent dimmed(SkyEvent event) {
        return event.weather()
                .filter(RED::contains)
                .map(red -> new SkyEvent(
                        event.id(),
                        event.name(),
                        event.when(),
                        event.chance(),
                        event.places(),
                        event.minutes(),
                        Optional.of(red + "_Partial"),
                        event.rank(),
                        event.warn(),
                        event.kind()))
                .orElse(event);
    }

    private long nearest(SkyMoment when, double day) {
        return switch (when) {
            case NIGHT -> SkyModel.nearestMidnight(day);
            case ANY_TIME -> (long) Math.floor(day);
            default -> model.nearestMeeting(kind(when), day);
        };
    }

    private double about(SkyMoment when, long moment) {
        return when == SkyMoment.NIGHT || when == SkyMoment.ANY_TIME ? moment : model.time(kind(when), moment);
    }

    private static boolean ofEclipses(SkyMoment when) {
        return when == SkyMoment.SOLAR_ECLIPSE || when == SkyMoment.LUNAR_ECLIPSE;
    }

    /** A new moon is when the Sun can go dark, a full moon when the Moon can. */
    private static EclipseKind kind(SkyMoment when) {
        return when == SkyMoment.SOLAR_ECLIPSE || when == SkyMoment.NEW_MOON ? EclipseKind.SOLAR : EclipseKind.LUNAR;
    }
}
