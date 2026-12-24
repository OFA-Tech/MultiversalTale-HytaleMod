package net.ofatech.multiversaltale.infrastructure.platforms.hytale.room;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Resource;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerRules;

/** The loaded Air Makers of one world. Only for the thread of that world. */
final class AirMakerWorld implements Resource<ChunkStore> {

    /** Kept here because a block's area can be gone before the block is. */
    final Map<Ref<ChunkStore>, Cell> machines = new IdentityHashMap<>();

    /** Who is placing a machine in this tick, because the block itself is not told. */
    final Map<Cell, PlayerId> placing = new HashMap<>();

    private final AirMakerRules rules;
    private HytaleAirBlocks blocks;

    AirMakerWorld(AirMakerRules rules) {
        this.rules = rules;
    }

    HytaleAirBlocks blocks(ChunkStore chunks) {
        if (blocks == null) {
            blocks = new HytaleAirBlocks(chunks, rules);
        }
        return blocks;
    }

    @Override
    public Resource<ChunkStore> clone() {
        return new AirMakerWorld(rules);
    }
}
