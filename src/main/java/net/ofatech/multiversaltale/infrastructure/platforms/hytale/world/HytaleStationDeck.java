package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;

/** A floor of stone, block by block. Not seen in game. */
public final class HytaleStationDeck implements StationDeck {

    private static final String FLOOR = "Rock_Stone";
    /** Blocks from the middle to the edge. */
    private static final int REACH = 3;

    @Override
    public CompletableFuture<Boolean> place(Spot middle) {
        return fill(middle, FLOOR);
    }

    @Override
    public CompletableFuture<Void> remove(Spot middle) {
        return fill(middle, BlockType.EMPTY_KEY).thenAccept(done -> {});
    }

    private static CompletableFuture<Boolean> fill(Spot middle, String block) {
        World world = Universe.get().getWorld(middle.world());
        if (world == null) {
            return CompletableFuture.completedFuture(false);
        }
        CompletableFuture<?> all = CompletableFuture.completedFuture(null);
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                int x = (int) middle.x() + dx;
                int y = (int) middle.y();
                int z = (int) middle.z() + dz;
                all = all.thenCompose(before -> set(world, x, y, z, block));
            }
        }
        return all.thenApply(done -> true);
    }

    private static CompletableFuture<Void> set(World world, int x, int y, int z, String block) {
        return world.getChunkStore()
                .getChunkSectionReferenceAsync(
                        ChunkUtil.chunkCoordinate(x),
                        ChunkUtil.chunkCoordinate(y),
                        ChunkUtil.chunkCoordinate(z),
                        GetChunkFlags.HIGH_PRIORITY)
                .thenAcceptAsync(
                        section -> {
                            if (section == null) {
                                throw new IllegalStateException("The deck's blocks could not be loaded");
                            }
                            int id = BlockType.getAssetMap().getIndex(block);
                            BlockOperations.setBlock(
                                    world.getChunkStore(),
                                    section,
                                    x,
                                    y,
                                    z,
                                    id,
                                    BlockType.getAssetMap().getAsset(id),
                                    RotationTuple.NONE_INDEX,
                                    FillerBlockUtil.NO_FILLER,
                                    SetBlockSettings.NONE);
                        },
                        world);
    }
}
