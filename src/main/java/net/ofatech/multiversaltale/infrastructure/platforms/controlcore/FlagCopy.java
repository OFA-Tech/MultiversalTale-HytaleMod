package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

    /** Under a turn's second, so that somebody who stays has a fresh copy at every turn. */
    private static final long AGAIN = Duration.ofMillis(500).toNanos();

    /** An older copy is no answer: nobody may have asked for a long time, and the flag set since. */
    private static final long STALE = Duration.ofSeconds(2).toNanos();

    private record Read(boolean set, long at) {}

    private final Predicate<String> has;
    private final Executor aside;
    private final LongSupplier nanos;
    private final Log log;
    private final Failures failures = new Failures();
    private final Map<String, Read> read = new ConcurrentHashMap<>();
    private final Map<String, Long> asked = new ConcurrentHashMap<>();
    private final Set<String> waiting = ConcurrentHashMap.newKeySet();
    private volatile boolean gone;

    FlagCopy(Predicate<String> has, Executor aside, LongSupplier nanos, Log log) {
        this.has = has;
        this.aside = aside;
        this.nanos = nanos;
        this.log = log;
    }

    /** A copy from before is no answer either. */
    void stop() {
        gone = true;
    }

    /** The server has one set of flags, so the player does not matter. */
    @Override
    public Optional<Boolean> reached(PlayerId player, String name) {
        if (gone) {
            return Optional.empty();
        }
        long now = nanos.getAsLong();
        Long last = asked.get(name);
        if ((last == null || now - last >= AGAIN) && waiting.add(name)) {
            asked.put(name, now);
            try {
                aside.execute(() -> read(name));
            } catch (RejectedExecutionException e) {
                // The link stopped between the question and here.
                waiting.remove(name);
                return Optional.empty();
            }
        }
        Read copy = read.get(name);
        return copy == null || now - copy.at() > STALE ? Optional.empty() : Optional.of(copy.set());
    }

    private void read(String name) {
        try {
            read.put(name, new Read(has.test(name), nanos.getAsLong()));
        } catch (LinkageError e) {
            // It will not fit a second later either.
            gone = true;
            log.error("HelixCore does not fit, so its flags are not asked again: zones waiting for one do nothing", e);
        } catch (RuntimeException | StackOverflowError | AssertionError e) {
            read.remove(name);
            failures.report(log, "flags", "HelixCore's flags cannot be read, so zones waiting for one do nothing", e);
        } finally {
            waiting.remove(name);
        }
    }
}
