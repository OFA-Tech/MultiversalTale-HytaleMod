package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;

/** What the search for a room reads from a world. It never loads land. */
public interface AirBlocks {

    /** What {@link #changes} answers for land that is not loaded. */
    int NOT_LOADED = -1;

    /** A number that differs after every block change in this area. */
    int changes(Area area);

    /** Only asked where the land is loaded. */
    BlockShape shape(Cell cell);

    /** Whether there is nothing between here and the sky. Only asked where the land is loaded. */
    boolean openToSky(Cell cell);
}
