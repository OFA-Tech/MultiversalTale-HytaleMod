package net.ofatech.multiversaltale.application.event;

import net.ofatech.multiversaltale.domain.ports.system.Log;

public final class Safely {

    private Safely() {}

    /** A repeating task that throws is never run again, so nothing gets out of it, not even an Error. */
    public static Runnable run(Runnable work, Log log) {
        return () -> {
            try {
                work.run();
            } catch (Throwable e) {
                log.error("A scheduled task failed", e);
            }
        };
    }
}
