package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.station.DeckRule;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;

/** The rule of {@link DeckRule} on the blocks of a world. Not seen in game. */
public final class HytaleStationDeck implements StationDeck {

    @Override
    public CompletableFuture<Outcome> place(Spot middle) {
        World world = Universe.get().getWorld(middle.world());
        return world == null
                ? CompletableFuture.completedFuture(Outcome.UNKNOWN)
                : onBlocks(world, middle, blocks -> DeckRule.place(blocks, middle));
    }

    @Override
    public CompletableFuture<Void> remove(Spot middle) {
        World world = Universe.get().getWorld(middle.world());
        if (world == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("The deck's world is not open"));
        }
        return onBlocks(world, middle, blocks -> DeckRule.remove(blocks, middle))
                .thenAccept(all -> {
                    if (!all) {
                        throw new IllegalStateException("Some of the deck's blocks could not be loaded");
                    }
                });
    }

    /** Loads the sections first, then does all of the work in one task of the world thread. */
    private static <T> CompletableFuture<T> onBlocks(World world, Spot middle, Function<DeckRule.Blocks, T> work) {
        Map<List<Integer>, CompletableFuture<Ref<ChunkStore>>> loading = new HashMap<>();
        for (int dx : new int[] {-DeckRule.REACH, DeckRule.REACH}) {
            for (int dz : new int[] {-DeckRule.REACH, DeckRule.REACH}) {
                List<Integer> area = area((int) middle.x() + dx, (int) middle.y(), (int) middle.z() + dz);
                loading.computeIfAbsent(
                        area,
                        at -> world.getChunkStore()
                                .getChunkSectionReferenceAsync(
                                        at.get(0), at.get(1), at.get(2), GetChunkFlags.HIGH_PRIORITY));
            }
        }
        return CompletableFuture.allOf(new ArrayList<>(loading.values()).toArray(CompletableFuture[]::new))
                .thenApplyAsync(loaded -> work.apply(blocks(world, loading)), world);
    }

    private static List<Integer> area(int x, int y, int z) {
        return List.of(ChunkUtil.chunkCoordinate(x), ChunkUtil.chunkCoordinate(y), ChunkUtil.chunkCoordinate(z));
    }

    private static DeckRule.Blocks blocks(World world, Map<List<Integer>, CompletableFuture<Ref<ChunkStore>>> loaded) {
        return new DeckRule.Blocks() {
            @Override
            public Optional<String> at(int x, int y, int z) {
                Ref<ChunkStore> reference = loaded.get(area(x, y, z)).join();
                BlockSection section = reference == null || !reference.isValid()
                        ? null
                        : world.getChunkStore().getStore().getComponent(reference, BlockSection.getComponentType());
                if (section == null) {
                    return Optional.empty();
                }
                FluidSection fluids =
                        world.getChunkStore().getStore().getComponent(reference, FluidSection.getComponentType());
                if (fluids != null && fluids.getFluidId(x, y, z) != 0) {
                    return Optional.of("Fluid");
                }
                int id = section.get(x, y, z);
                if (id == BlockType.EMPTY_ID) {
                    return Optional.of(DeckRule.EMPTY);
                }
                BlockType block = BlockType.getAssetMap().getAsset(id);
                return Optional.of(block == null ? "Unknown" : block.getId());
            }

            @Override
            public void set(int x, int y, int z, String block) {
                int id = BlockType.getAssetMap().getIndex(block);
                BlockOperations.setBlock(
                        world.getChunkStore(),
                        loaded.get(area(x, y, z)).join(),
                        x,
                        y,
                        z,
                        id,
                        BlockType.getAssetMap().getAsset(id),
                        RotationTuple.NONE_INDEX,
                        FillerBlockUtil.NO_FILLER,
                        SetBlockSettings.NONE);
            }
        };
    }
}
