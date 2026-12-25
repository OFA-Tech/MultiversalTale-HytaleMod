package net.ofatech.multiversaltale.application.component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Which failures are news for the log: a first one, a different one, and once a minute running out of memory and the like. */
public final class Failures {

    private static final long AGAIN = TimeUnit.MINUTES.toNanos(1);

    private final Map<String, String> last = new ConcurrentHashMap<>();
    /** When a broken machine was last told, by kind: every player and world hits the same one. */
    private final Map<String, Long> told = new ConcurrentHashMap<>();

    private final LongSupplier nanos;

    public Failures() {
        this(System::nanoTime);
    }

    Failures(LongSupplier nanos) {
        this.nanos = nanos;
    }

    public boolean news(String what, Throwable e) {
        String kind = e.getClass().getName() + ": " + e.getMessage();
        boolean changed = news(what, kind);
        if (!(e instanceof OutOfMemoryError || e instanceof InternalError)) {
            return changed;
        }
        long now = nanos.getAsLong();
        boolean[] due = {false};
        told.compute(same(kind), (key, before) -> {
            due[0] = before == null || now - before >= AGAIN;
            return due[0] ? now : before;
        });
        return due[0];
    }

    public boolean news(String what, String kind) {
        String same = same(kind);
        return !same.equals(last.put(what, same));
    }

    /** A message with a tick, a place or an object's hash in it is the same failure every time. */
    private static String same(String kind) {
        return kind.replaceAll("@\\p{XDigit}{4,}\\b", "@").replaceAll("\\d+", "");
    }

    /** Drops what is kept about one player. */
    public void forget(PlayerId player) {
        last.keySet().removeIf(what -> what.endsWith(" " + player.value()));
    }

    public void worked(String what) {
        last.remove(what);
    }
}
