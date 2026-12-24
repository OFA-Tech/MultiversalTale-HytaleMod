package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;

/** What the search for a room reads from a world. It never loads land. */
public interface AirBlocks {

    /** What {@link #changes} answers for land that is not loaded. */
    int NOT_LOADED = -1;

    /** What {@link #rules} answers while other mods still have to be asked about a block that was read. */
    int NOT_ASKED = -1;

    /** Another number whenever what other mods say about blocks has changed, so that shapes read before may be wrong. */
    int rules();

    /** A number that differs after every block change in this area. */
    int changes(Area area);

    /** Only asked where the land is loaded. */
    BlockShape shape(Cell cell);

    /** Whether there is nothing between here and the sky. Only asked where the land is loaded. */
    boolean openToSky(Cell cell);
}
