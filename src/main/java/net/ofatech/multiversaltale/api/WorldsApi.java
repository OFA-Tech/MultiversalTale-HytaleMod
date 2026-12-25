package net.ofatech.multiversaltale.api;

import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.DangerNow;
import net.ofatech.multiversaltale.domain.model.place.WorldDetails;

/** What can be read about worlds. Nothing here loads or changes one. Can be called from any thread. */
public interface WorldsApi {

    /** @param world the world's name */
    WorldDetails at(String world);

    /** @return the dangers that fill or are not yet empty for the player, by id; none for one who is not on the server */
    Map<String, DangerNow> dangers(PlayerId player);
}
