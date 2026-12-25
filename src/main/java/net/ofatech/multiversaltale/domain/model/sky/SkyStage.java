package net.ofatech.multiversaltale.domain.model.sky;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.sky.SkyAgenda.Occurrence;

/** What one world shows. One event at a time: one started by hand, the latest first, then by rank and id. */
public final class SkyStage {

    private final Deque<Occurrence> byHand = new ArrayDeque<>();
    private final Set<String> stopped = new HashSet<>();
    private Shown shown;

    public enum Reason {
        OVER,
        STOPPED,
        REPLACED
    }

    public record Shown(Occurrence occurrence, boolean byHand) {

        public SkyEvent event() {
            return occurrence.event();
        }
    }

    public record Ended(Shown shown, Reason why) {}

    public record Change(Optional<Ended> ended, Optional<Shown> started) {}

    /** What ended and what started since the last turn. */
    public Optional<Change> turn(SkyAgenda agenda, String place, double day) {
        byHand.removeIf(one -> !covers(one, day) || !agenda.has(one.event().id()));
        Optional<Shown> winner = Optional.ofNullable(byHand.peekFirst())
                .map(one -> new Shown(one, true))
                .or(() -> agenda.running(place, day).stream()
                        .filter(one -> !stopped.contains(key(one)))
                        .findFirst()
                        .map(one -> new Shown(one, false)));
        Shown before = shown;
        if (before != null && winner.filter(now -> same(before, now)).isPresent()) {
            shown = winner.get();
            return Optional.empty();
        }
        shown = winner.orElse(null);
        Optional<Ended> ended = Optional.ofNullable(before).map(old -> new Ended(old, why(agenda, old, day)));
        return ended.isEmpty() && winner.isEmpty() ? Optional.empty() : Optional.of(new Change(ended, winner));
    }

    /** The caller has checked that the event belongs to this world. It shows from the next turn on. */
    public void start(SkyAgenda agenda, SkyEvent event, double day) {
        byHand.addFirst(new Occurrence(event, day, day + agenda.length(event, day)));
    }

    /** Ends what is shown. False if nothing is. */
    public boolean stop() {
        // One started a moment ago may not have been shown yet.
        Occurrence wanted = byHand.isEmpty() ? (shown == null ? null : shown.occurrence()) : byHand.peekFirst();
        if (wanted == null) {
            return false;
        }
        String key = key(wanted);
        stopped.add(key);
        byHand.removeIf(one -> key(one).equals(key));
        return true;
    }

    public Optional<Shown> shown() {
        return Optional.ofNullable(shown);
    }

    private Reason why(SkyAgenda agenda, Shown old, double day) {
        if (!agenda.has(old.event().id()) || stopped.contains(key(old.occurrence()))) {
            return Reason.STOPPED;
        }
        return covers(old.occurrence(), day) ? Reason.REPLACED : Reason.OVER;
    }

    private static boolean same(Shown one, Shown other) {
        return key(one.occurrence()).equals(key(other.occurrence()));
    }

    private static boolean covers(Occurrence one, double day) {
        return one.start() <= day && day < one.end();
    }

    private static String key(Occurrence one) {
        return one.event().id() + "@" + one.start();
    }
}
