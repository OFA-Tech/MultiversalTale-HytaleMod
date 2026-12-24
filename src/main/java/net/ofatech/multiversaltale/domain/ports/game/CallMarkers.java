package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.space.EmergencyCall;

/** Marks callers on the map and the compass. */
@FunctionalInterface
public interface CallMarkers {

    /** @param calls the open calls a player can see now; asked again and again, from any thread */
    void show(Function<PlayerId, List<EmergencyCall>> calls);
}
