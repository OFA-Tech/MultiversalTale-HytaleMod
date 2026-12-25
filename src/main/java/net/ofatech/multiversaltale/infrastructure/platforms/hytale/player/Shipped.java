package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Whether this server has the particles a sign needs; each one that is missing is logged once. */
final class Shipped {

    private final Predicate<String> there;
    private final Log log;
    private final Set<String> missing = ConcurrentHashMap.newKeySet();

    Shipped(Predicate<String> there, Log log) {
        this.there = there;
        this.log = log;
    }

    boolean all(String... particles) {
        for (String name : particles) {
            if (!there.test(name)) {
                if (missing.add(name)) {
                    log.warn("There is no particle " + name + " here, so nothing falls that would need it");
                }
                return false;
            }
        }
        return true;
    }
}
