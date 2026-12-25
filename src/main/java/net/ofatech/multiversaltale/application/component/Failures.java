package net.ofatech.multiversaltale.application.component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Which failures are news for the log: a first one, a different one, and running out of memory and the like. */
public final class Failures {

    private final Map<String, String> last = new ConcurrentHashMap<>();

    public boolean news(String what, Throwable e) {
        return news(what, e.getClass().getName() + ": " + e.getMessage()) || e instanceof VirtualMachineError;
    }

    public boolean news(String what, String kind) {
        return !kind.equals(last.put(what, kind));
    }

    public void worked(String what) {
        last.remove(what);
    }
}
