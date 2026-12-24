package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;

/** What the game asks and tells us about the blocks of Air Makers. Called on the thread of their world. */
public interface AirMakerRules {

    /** @return why not, in the player's language, or empty if it is allowed */
    Optional<String> whyNotPlace(PlayerId player);

    /**
     * @param player empty for an explosion and anything else that is no player
     * @return why not, in the player's language, or empty if it is allowed or there is no machine
     */
    Optional<String> whyNotBreak(String world, Cell machine, Optional<PlayerId> player);

    void placed(String world, Cell machine, Optional<PlayerId> owner);

    void load(String world, Cell machine, Optional<PlayerId> owner, SavedRoom saved);

    void unload(String world, Cell machine);

    void broken(String world, Cell machine);

    /** Call on every tick of a world, always with the same blocks. */
    void tick(String world, AirBlocks blocks);

    AirMakerScreen open(PlayerId player, String world, Cell machine);
}
