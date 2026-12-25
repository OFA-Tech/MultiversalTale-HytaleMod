package net.ofatech.multiversaltale.domain.model.sky;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.sky.SkyAgenda.Occurrence;

/** What one world shows. One event at a time: one started by hand, the latest first, then by rank and id. */
public final class SkyStage {

    private final Deque<Occurrence> byHand = new ArrayDeque<>();
    /** What was stopped, and when it would have been over. */
    private final Map<String, Double> stopped = new HashMap<>();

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
        stopped.values().removeIf(end -> day >= end);
        byHand.removeIf(one -> !covers(one, day) || !agenda.has(one.event().id()));
        Optional<Shown> winner = Optional.ofNullable(byHand.peekFirst())
                // As the list has it now: an admin may have changed it since the start.
                .map(one -> new Shown(
                        new Occurrence(agenda.event(one.event().id()).orElseThrow(), one.start(), one.end()), true))
                .or(() -> agenda.running(place, day).stream()
                        .filter(one -> !stopped(one))
                        .findFirst()
                        .map(one -> new Shown(one, false)));
        Shown before = shown;
        if (before != null
                && winner.filter(now -> same(before, now) || goesOn(before, now))
                        .isPresent()) {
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

    public boolean startedByHand(String id) {
        return byHand.stream().anyMatch(one -> one.event().id().equals(id));
    }

    /** Ends this event, shown or started. False if it is neither. */
    public boolean stopEvent(String id) {
        List<Occurrence> of = new ArrayList<>(byHand);
        if (shown != null) {
            of.add(shown.occurrence());
        }
        of.removeIf(one -> !one.event().id().equals(id) || stopped(one));
        of.forEach(this::stop);
        return !of.isEmpty();
    }

    /** Ends what is shown. False if nothing is. */
    public boolean stop() {
        Occurrence wanted = wanted();
        return wanted != null && stop(wanted);
    }

    /** The id of the event {@link #stop()} would end. */
    public Optional<String> stopping() {
        return Optional.ofNullable(wanted()).map(one -> one.event().id());
    }

    // One started a moment ago may not have been shown yet.
    private Occurrence wanted() {
        return byHand.isEmpty() ? (shown == null ? null : shown.occurrence()) : byHand.peekFirst();
    }

    /** Stops what is shown, if it is still the one {@code seen} names. */
    public boolean stop(String seen) {
        return showing().filter(seen::equals).isPresent() && stop(shown.occurrence());
    }

    private boolean stop(Occurrence wanted) {
        String key = key(wanted);
        stopped.put(key, wanted.end());
        byHand.removeIf(one -> key(one).equals(key));
        return true;
    }

    public boolean stopped(Occurrence one) {
        return stopped.containsKey(key(one));
    }

    /** A name for what is shown, different for each time an event runs. */
    public Optional<String> showing() {
        return shown().map(now -> key(now.occurrence()));
    }

    public Optional<Shown> shown() {
        return Optional.ofNullable(shown);
    }

    private Reason why(SkyAgenda agenda, Shown old, double day) {
        if (!agenda.has(old.event().id()) || stopped(old.occurrence())) {
            return Reason.STOPPED;
        }
        return covers(old.occurrence(), day) ? Reason.REPLACED : Reason.OVER;
    }

    /** The next of the same event began while this one ran: to a player it is one that lasts longer. */
    private boolean goesOn(Shown before, Shown now) {
        return !now.byHand() && !stopped(before.occurrence()) && continues(now.occurrence());
    }

    public boolean continues(Occurrence next) {
        return shown != null
                && !shown.byHand()
                && shown.event().id().equals(next.event().id())
                && shown.event().weather().equals(next.event().weather())
                && next.start() < shown.occurrence().end();
    }

    private static boolean same(Shown one, Shown other) {
        return key(one.occurrence()).equals(key(other.occurrence()))
                && one.event().weather().equals(other.event().weather());
    }

    private static boolean covers(Occurrence one, double day) {
        return one.start() <= day && day < one.end();
    }

    private static String key(Occurrence one) {
        return one.event().id() + "@" + one.start();
    }
}
