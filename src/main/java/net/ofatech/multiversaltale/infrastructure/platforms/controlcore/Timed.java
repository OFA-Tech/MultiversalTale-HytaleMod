package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.LongSupplier;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.component.StrikeCount;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Questions to another mod's service on a world's thread: an Error is contained and a slow one is switched off. */
final class Timed<S> {

    private static final long SLOW = Duration.ofMillis(10).toNanos();

    private final String what;
    private final Log log;
    private final LongSupplier nanos;
    private final Failures failures = new Failures();
    /**
     * By object, so a mod that is loaded again starts afresh, and by question: a source slow for one thing and quick for
     * another would otherwise never reach five.
     */
    private final Map<S, Map<String, StrikeCount>> strikes = Collections.synchronizedMap(new WeakHashMap<>());

    Timed(String what, Log log, LongSupplier nanos) {
        this.what = what;
        this.log = log;
        this.nanos = nanos;
    }

    /** Null, which is no answer, also from one that is switched off. */
    <R> R ask(S source, String about, Function<S, R> question) {
        Map<String, StrikeCount> counts = strikes.computeIfAbsent(source, unused -> new ConcurrentHashMap<>());
        StrikeCount count = counts.computeIfAbsent(about, unused -> new StrikeCount());
        if (counts.values().stream().anyMatch(StrikeCount::off)) {
            return null;
        }
        long start = nanos.getAsLong();
        boolean good = false;
        try {
            R answer = question.apply(source);
            good = nanos.getAsLong() - start <= SLOW;
            return answer;
        } catch (Error e) {
            // ControlCore logs exceptions, but an Error would end the player's whole turn.
            failures.report(
                    log,
                    source.getClass().getName(),
                    "The " + what + " " + source.getClass().getName() + " is broken",
                    e);
            return null;
        } finally {
            if (count.count(good)) {
                log.warn("The " + what + " " + source.getClass().getName() + " is not asked again until its mod is"
                        + " loaded again or the server restarts: " + StrikeCount.OUT
                        + " calls in a row threw or took more than 10 ms");
            }
        }
    }
}
