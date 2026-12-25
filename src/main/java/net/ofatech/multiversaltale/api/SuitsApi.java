package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.SuitKind;

/** Suits that protect against the dangers. Can be called from any thread. */
public interface SuitsApi {

    /**
     * Makes an item of yours a suit. A suit is data: none of your code runs while it is worn. If two mods add the same
     * item, the higher priority wins, then the mod id that comes first in the alphabet. A suit that is refused (a value
     * out of range, or our basic suit's item) says why in one line of the log.
     *
     * @return close it when your mod stops; the item then protects nothing and keeps its durability, which is its gas
     */
    Subscription register(String modId, int priority, SuitKind suit);
}
