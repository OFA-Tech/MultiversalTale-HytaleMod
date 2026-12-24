package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.room.Tightness;

/** What the game asks and tells us about the blocks of Air Makers. Called on the thread of their world. */
public interface AirMakerRules {

    /** @return why not, in the player's language, or empty if it is allowed */
    Optional<String> whyNotPlace(PlayerId player);

    /**
     * @param player empty for an explosion and anything else that is no player
     * @return why not, in the player's language, or empty if it is allowed or there is no machine
     */
    Optional<String> whyNotBreak(String world, Cell machine, Optional<PlayerId> player);

    /** @param runByMod whether another mod says if it runs and how much it can fill */
    void placed(String world, Cell machine, Optional<PlayerId> owner, boolean runByMod);

    void load(String world, Cell machine, Optional<PlayerId> owner, SavedRoom saved, boolean runByMod);

    void unload(String world, Cell machine);

    void broken(String world, Cell machine);

    /** Call on every tick of a world, always with the same blocks. */
    void tick(String world, AirBlocks blocks);

    /**
     * @param block the id of the block as it is now, for example of an open door
     * @param base the id of the block it is a state of
     */
    Tightness tightness(String block, String base);

    /** Another number whenever {@link #tightness} may answer something else than before. Never negative. */
    int tightnessVersion();

    /** Whether other mods were asked about every block. If not, {@link #tightness} may change before the next tick. */
    boolean tightnessAsked();

    /** The world has closed, and one of the same name that opens later may be another one. */
    void closed(String world);

    AirMakerScreen open(PlayerId player, String world, Cell machine);
}
