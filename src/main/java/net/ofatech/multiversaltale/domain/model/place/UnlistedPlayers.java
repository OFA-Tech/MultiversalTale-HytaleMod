package net.ofatech.multiversaltale.domain.model.place;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Whom we have taken off whose player list. */
public final class UnlistedPlayers {

    private final BiConsumer<PlayerId, PlayerId> takeOff;
    private final BiConsumer<PlayerId, PlayerId> putBack;
    private final Map<PlayerId, Set<PlayerId>> off = new HashMap<>();

    /** Both take the viewer, then the player on the viewer's list. */
    public UnlistedPlayers(BiConsumer<PlayerId, PlayerId> takeOff, BiConsumer<PlayerId, PlayerId> putBack) {
        this.takeOff = takeOff;
        this.putBack = putBack;
    }

    /** The game lists people again by itself, so whoever is not seen is taken off every time. */
    public synchronized void update(PlayerId viewer, Collection<PlayerId> others, Predicate<PlayerId> seen) {
        Set<PlayerId> before = off.getOrDefault(viewer, Set.of());
        Set<PlayerId> now = new HashSet<>();
        for (PlayerId other : others) {
            if (!seen.test(other)) {
                takeOff.accept(viewer, other);
                now.add(other);
            } else if (before.contains(other)) {
                putBack.accept(viewer, other);
            }
        }
        if (now.isEmpty()) {
            off.remove(viewer);
        } else {
            off.put(viewer, now);
        }
    }

    public synchronized void forget(PlayerId viewer) {
        off.remove(viewer);
    }

    public synchronized void showAll() {
        off.forEach((viewer, others) -> others.forEach(other -> putBack.accept(viewer, other)));
        off.clear();
    }
}
