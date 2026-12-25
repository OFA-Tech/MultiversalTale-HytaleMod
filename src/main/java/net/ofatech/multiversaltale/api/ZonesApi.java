package net.ofatech.multiversaltale.api;

import java.util.List;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;

/** Dangers in one part of a place. Can be called from any thread. */
public interface ZonesApi {

    /**
     * Adds a zone from its JSON text. An admin's file in the folder {@code zones} with the same id changes it. If two
     * mods add the same id, the higher priority wins, then the mod that comes first in the alphabet.
     *
     * @return close it to take the zone out again
     * @throws IllegalArgumentException with the wrong field and the reason
     */
    Subscription register(String modId, int priority, String zone);

    /**
     * Why zones or files are off, as far as this is known now. Files are as they were at the start or the last
     * {@code /places reload}; a missing biome or answer is only found once a player is in the zone.
     */
    List<PlaceCatalog.Problem> problems();
}
