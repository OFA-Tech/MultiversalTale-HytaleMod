package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BasePlan;
import net.ofatech.multiversaltale.domain.model.room.Cell;

/** The blocks where a launch base goes. */
public interface LaunchBaseSite {

    /**
     * @param block the item of the block, or what fills the cell without being a block (water); empty if nothing is there
     * @param solid whether a building can stand on it
     */
    record Block(String block, boolean solid) {}

    /** Quarter turns from facing -z. Empty while the player is not in a world. */
    OptionalInt heading(PlayerId player);

    boolean mainWorld(String world);

    /** Loads what it needs. Empty if the world is not open or a part could not be loaded. */
    CompletableFuture<Optional<Map<Cell, Block>>> read(String world, Collection<Cell> cells);

    /** Sets these parts in order. False if it could not; some may have been set. */
    CompletableFuture<Boolean> build(String world, List<BasePlan.Part> parts, int facing);

    /** Empties these cells in order. False if it could not. */
    CompletableFuture<Boolean> empty(String world, List<Cell> cells);
}
