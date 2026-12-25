package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.api.ProgressSource;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * Another mod's server-wide flags, copied on a thread of their own: HelixCore's {@code has} waits while a flag is being
 * written to disk, and a player's turn must not.
 */
final class FlagCopy implements ProgressSource {

    private static final long FRESH = Duration.ofSeconds(1).toNanos();
    private static final long STUCK = Duration.ofSeconds(10).toNanos();

    private final Predicate<String> has;
    private final Executor aside;
    private final LongSupplier nanos;
    private final Log log;
    private final Failures failures = new Failures();
    private final Map<String, Boolean> read = new ConcurrentHashMap<>();
    private final Map<String, Long> asked = new ConcurrentHashMap<>();
    private final Map<String, Long> waiting = new ConcurrentHashMap<>();

    FlagCopy(Predicate<String> has, Executor aside, LongSupplier nanos, Log log) {
        this.has = has;
        this.aside = aside;
        this.nanos = nanos;
        this.log = log;
    }

    /** The server has one set of flags, so the player does not matter. */
    @Override
    public Optional<Boolean> reached(PlayerId player, String name) {
        long now = nanos.getAsLong();
        Long since = waiting.get(name);
        if (since != null) {
            return now - since >= STUCK ? Optional.empty() : Optional.ofNullable(read.get(name));
        }
        Long last = asked.get(name);
        if ((last == null || now - last >= FRESH) && waiting.putIfAbsent(name, now) == null) {
            asked.put(name, now);
            try {
                aside.execute(() -> read(name));
            } catch (RejectedExecutionException e) {
                // The link stopped between the question and here.
                waiting.remove(name);
                return Optional.empty();
            }
        }
        return Optional.ofNullable(read.get(name));
    }

    private void read(String name) {
        try {
            read.put(name, has.test(name));
        } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
            read.remove(name);
            failures.report(log, "flags", "HelixCore's flags cannot be read, so zones waiting for one do nothing", e);
        } finally {
            waiting.remove(name);
        }
    }
}
