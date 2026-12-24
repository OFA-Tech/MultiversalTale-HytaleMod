package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;

/** The blocks of Air Makers in the game. */
public interface AirMakerBlocks {

    /** Call once, during setup. */
    void connect(AirMakerRules rules);

    /** Keeps this with the block. Only on the thread of its world, and only while the block is loaded. */
    void save(String world, Cell machine, SavedRoom room);

    /** Shows short marks that only this player sees. */
    void mark(PlayerId player, String world, List<Cell> way);
}
