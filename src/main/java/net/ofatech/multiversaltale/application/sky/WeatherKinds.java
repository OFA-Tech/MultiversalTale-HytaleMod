package net.ofatech.multiversaltale.application.sky;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.sky.WeatherKind;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The weather kinds other mods added. Safe to use from any thread. */
public final class WeatherKinds {

    private static final String OURS = "multiversaltale";
    private static final long SLOW = Duration.ofMillis(10).toNanos();
    private static final int STRIKES_OUT = 5;

    private final Log log;
    private final LongSupplier nanos;
    private final List<Added> added = new CopyOnWriteArrayList<>();
    private final Failures failures;

    private BiConsumer<String, WeatherKind> settings = (modId, kind) -> {};

    public WeatherKinds(Log log, LongSupplier nanos) {
        this.log = log;
        this.nanos = nanos;
        failures = new Failures(nanos);
    }

    public synchronized Subscription add(String modId, int priority, WeatherKind kind) {
        if (modId == null || modId.isBlank()) {
            throw new IllegalArgumentException("modId needs a text, not " + (modId == null ? "null" : "a blank one"));
        }
        if (kind == null) {
            throw new IllegalArgumentException("kind needs a value, not null");
        }
        if (OURS.equals(modId) || !kind.id().startsWith(modId + ":")) {
            throw new IllegalArgumentException(
                    kind.id() + " is refused: a kind's id starts with the adding mod's own id and a colon");
        }
        // Not ControlCore's clash table: it tells mods apart by their id, and both of these gave the same one.
        if (winner(kind.id()).isPresent()) {
            log.warn("The weather kind " + kind.id() + " was added more than once; the higher priority wins, then the"
                    + " first");
        }
        Added one = new Added(modId, priority, kind);
        added.add(one);
        offer(one);
        return () -> added.remove(one);
    }

    /** The one with the higher priority wins, then the first. */
    public Optional<WeatherKind> find(String id) {
        return winner(id).map(one -> one.kind);
    }

    private Optional<Added> winner(String id) {
        Added found = null;
        for (Added one : added) {
            if (one.kind.id().equals(id) && (found == null || one.priority > found.priority)) {
                found = one;
            }
        }
        return Optional.ofNullable(found);
    }

    public List<WeatherKind> of(String modId) {
        return added.stream()
                .filter(one -> one.modId.equals(modId))
                .map(one -> one.kind.id())
                .distinct()
                .map(id -> find(id).orElseThrow())
                .toList();
    }

    /** Gives every kind, also those added later, its switch. */
    synchronized void offer(BiConsumer<String, WeatherKind> switches) {
        settings = switches;
        added.forEach(this::offer);
    }

    private void offer(Added one) {
        try {
            settings.accept(one.modId, one.kind);
        } catch (Throwable e) {
            log.error("The switch of the weather kind " + one.kind.id() + " cannot be made, so it is always on", e);
        }
    }

    /** Whether it can hurt somebody as the switches are now. */
    boolean dangerous(String id, PlaceSettings current) {
        return find(id).filter(kind -> kind.hurts() && allowed(kind, current)).isPresent();
    }

    /** Whether its strikes may be called as the switches are now. */
    boolean allowed(WeatherKind kind, PlaceSettings current) {
        return !off(kind.id())
                && current.weatherKind(kind.id())
                && (!kind.hurts() || current.weatherHurts())
                && (!kind.breaksBlocks() || current.weatherBreaksBlocks());
    }

    /** Takes out the kinds of mods that are not loaded any more. */
    void prune(Predicate<Object> runs) {
        added.removeIf(one -> !runs.test(one.kind.strike()));
    }

    boolean off(String id) {
        return winner(id).map(one -> one.off).orElse(false);
    }

    /** Calls another mod's strike; false if it threw. Five calls in a row that throw or are slow end the kind. */
    boolean call(WeatherKind kind, Runnable strike) {
        Optional<Added> one = winner(kind.id());
        long before = nanos.getAsLong();
        Throwable thrown = null;
        try {
            strike.run();
        } catch (Throwable e) {
            thrown = e;
            failures.report(log, "weather kind " + kind.id(), "The weather kind " + kind.id() + " failed", e);
        }
        boolean good = thrown == null && nanos.getAsLong() - before <= SLOW;
        if (thrown == null) {
            failures.worked("weather kind " + kind.id());
        }
        one.ifPresent(added -> added.count(good, log));
        return thrown == null;
    }

    synchronized void stop() {
        added.clear();
        settings = (modId, kind) -> {};
    }

    /** Not a record: the same kind added twice must be two. */
    private static final class Added {

        private final String modId;
        private final int priority;
        private final WeatherKind kind;
        /** Failed or slow calls in a row. Kept here, so whoever takes over starts afresh. */
        private final AtomicInteger bad = new AtomicInteger();

        private volatile boolean off;

        private Added(String modId, int priority, WeatherKind kind) {
            this.modId = modId;
            this.priority = priority;
            this.kind = kind;
        }

        private void count(boolean good, Log log) {
            if (good) {
                bad.set(0);
            } else if (bad.incrementAndGet() >= STRIKES_OUT && !off) {
                off = true;
                String line = "The weather kind " + kind.id() + " failed or took over 10 ms " + STRIKES_OUT
                        + " times in a row. It does not strike again until its mod is loaded again or the server"
                        + " restarts; its sky stays";
                log.warn(line);
            }
        }
    }
}
