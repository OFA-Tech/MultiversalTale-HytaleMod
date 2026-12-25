package net.ofatech.multiversaltale.application.component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Which failures are news for the log: a first one, a different one, and running out of memory and the like. */
public final class Failures {

    private final Map<String, String> last = new ConcurrentHashMap<>();

    public boolean news(String what, Throwable e) {
        boolean broken = e instanceof OutOfMemoryError || e instanceof InternalError;
        return news(what, e.getClass().getName() + ": " + e.getMessage()) || broken;
    }

    public boolean news(String what, String kind) {
        // A message with a tick, a place or an object's hash in it is the same failure every time.
        String same = kind.replaceAll("@\\p{XDigit}{4,}\\b", "@").replaceAll("\\d+", "");
        return !same.equals(last.put(what, same));
    }

    /** Drops what is kept about one player. */
    public void forget(PlayerId player) {
        last.keySet().removeIf(what -> what.endsWith(" " + player.value()));
    }

    public void worked(String what) {
        last.remove(what);
    }
}
