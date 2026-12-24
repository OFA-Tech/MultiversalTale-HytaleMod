package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;

/** What can harm players. Can be called from any thread. */
public interface DangersApi {

    /**
     * Adds a danger. If two mods add the same id, the higher priority wins, then the mod that comes first in the alphabet.
     * How strong it is at a spot comes from {@link DangerSource}; without one it is never there.
     *
     * @param priority use 0 unless it is meant to replace another mod's
     * @return close it to take the danger out again; its meters, warnings and effects then end
     * @throws IllegalArgumentException if another danger's id gives the same setting
     */
    Subscription register(String modId, int priority, Danger danger);
}
