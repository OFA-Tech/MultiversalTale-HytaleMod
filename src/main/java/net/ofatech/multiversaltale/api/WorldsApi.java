package net.ofatech.multiversaltale.api;

import java.util.List;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.DangerNow;
import net.ofatech.multiversaltale.domain.model.place.WorldDetails;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;

/** What can be read about worlds. Nothing here loads or changes one. Can be called from any thread. */
public interface WorldsApi {

    /** @param world the world's name */
    WorldDetails at(String world);

    /** The sun, the planets and the moons our sheets name, by id, also those nobody can go to. */
    List<SkyBody> bodies();

    /** @return the dangers that fill or are not yet empty for the player, by id; none for one who is not on the server */
    Map<String, DangerNow> dangers(PlayerId player);
}
