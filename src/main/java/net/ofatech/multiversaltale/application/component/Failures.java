package net.ofatech.multiversaltale.application.component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * Which failures are news for the log: a first one and a different one, but each task's kind of error once a minute
 * at most, and running out of memory and the like once a minute.
 */
public final class Failures {

    private static final long AGAIN = TimeUnit.MINUTES.toNanos(1);

    /** Players' turns are one task, whoever's they are. */
    private static final Pattern PLAYER = Pattern.compile("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");

    /** More than any healthy server has at once; world names and messages are in the keys. */
    private static final int KEPT = 1000;

    private final Map<String, String> last = recent();
    private final Map<String, Long> told = recent();
    private final Set<String> inFull = Collections.newSetFromMap(recent());

    private final LongSupplier nanos;

    public Failures() {
        this(System::nanoTime);
    }

    public Failures(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** Writes it if it is news: in full the first time, afterwards as one line. */
    public void report(Log log, String what, String message, Throwable e) {
        if (!news(what, e)) {
            return;
        }
        // Every player and world hits the same broken machine, so that is written in full once for all of them.
        String task = serious(e) ? "" : task(what);
        if (inFull.add(task + ' ' + same(kind(e)))) {
            log.error(message, e);
        } else {
            log.warn(message + ": " + e);
        }
    }

    boolean news(String what, Throwable e) {
        String kind = kind(e);
        if (!serious(e)) {
            return news(what, kind);
        }
        // Every player and world hits the same broken machine.
        last.put(what, same(kind));
        return due(same(kind));
    }

    public boolean news(String what, String kind) {
        String same = same(kind);
        if (same.equals(last.get(what)) || !due(task(what) + ' ' + same.split(":", 2)[0])) {
            return false;
        }
        last.put(what, same);
        return true;
    }

    private boolean due(String slot) {
        long now = nanos.getAsLong();
        boolean[] due = {false};
        told.compute(slot, (key, before) -> {
            due[0] = before == null || now - before >= AGAIN;
            return due[0] ? now : before;
        });
        return due[0];
    }

    private static boolean serious(Throwable e) {
        return e instanceof OutOfMemoryError || e instanceof InternalError;
    }

    private static String kind(Throwable e) {
        return e.getClass().getName() + ": " + e.getMessage();
    }

    private static String task(String what) {
        return PLAYER.matcher(what).replaceAll("");
    }

    /** A message with a tick, a place or an object's hash in it is the same failure every time. */
    private static String same(String kind) {
        return kind.replaceAll("@\\p{XDigit}{4,}\\b", "@").replaceAll("\\d+", "");
    }

    /** Keeps what was seen lately, so that a failure that goes on stays known however many others there are. */
    private static <V> Map<String, V> recent() {
        return Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > KEPT;
            }
        });
    }

    int remembered() {
        return last.size() + told.size() + inFull.size();
    }

    /** Drops what is kept about one player. */
    public void forget(PlayerId player) {
        last.keySet().removeIf(what -> what.endsWith(" " + player.value()));
    }

    public void worked(String what) {
        last.remove(what);
    }
}
