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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.IntFunction;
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
                .thenAccept(HytaleStationDeck::removed);
    }

    /** A failure keeps the station's record, so the removal is tried again. */
    static void removed(boolean all) {
        if (!all) {
            throw new IllegalStateException("Some of the deck's blocks could not be loaded");
        }
    }

    /** The chunk sections the floor lies in: it is narrower than a section, so its corners name them all. */
    static Set<List<Integer>> sections(Spot middle) {
        Set<List<Integer>> sections = new HashSet<>();
        for (int dx : new int[] {-DeckRule.REACH, DeckRule.REACH}) {
            for (int dz : new int[] {-DeckRule.REACH, DeckRule.REACH}) {
                sections.add(section((int) middle.x() + dx, (int) middle.y(), (int) middle.z() + dz));
            }
        }
        return sections;
    }

    /** What the rule is told is there: water counts before the block, and a block nobody knows is not empty. */
    static String name(int fluid, int block, IntFunction<String> blocks) {
        if (fluid != 0) {
            return "Fluid";
        }
        if (block == BlockType.EMPTY_ID) {
            return DeckRule.EMPTY;
        }
        String id = blocks.apply(block);
        return id == null ? "Unknown" : id;
    }

    /** Loads the sections first, then does all of the work in one task of the world thread. */
    private static <T> CompletableFuture<T> onBlocks(World world, Spot middle, Function<DeckRule.Blocks, T> work) {
        Map<List<Integer>, CompletableFuture<Ref<ChunkStore>>> loading = new HashMap<>();
        for (List<Integer> section : sections(middle)) {
            loading.put(
                    section,
                    world.getChunkStore()
                            .getChunkSectionReferenceAsync(
                                    section.get(0), section.get(1), section.get(2), GetChunkFlags.HIGH_PRIORITY));
        }
        return CompletableFuture.allOf(new ArrayList<>(loading.values()).toArray(CompletableFuture[]::new))
                .thenApplyAsync(loaded -> work.apply(blocks(world, loading)), world);
    }

    private static List<Integer> section(int x, int y, int z) {
        return List.of(ChunkUtil.chunkCoordinate(x), ChunkUtil.chunkCoordinate(y), ChunkUtil.chunkCoordinate(z));
    }

    private static DeckRule.Blocks blocks(World world, Map<List<Integer>, CompletableFuture<Ref<ChunkStore>>> loaded) {
        return new DeckRule.Blocks() {
            @Override
            public Optional<String> at(int x, int y, int z) {
                Ref<ChunkStore> reference = loaded.get(section(x, y, z)).join();
                BlockSection section = reference == null || !reference.isValid()
                        ? null
                        : world.getChunkStore().getStore().getComponent(reference, BlockSection.getComponentType());
                if (section == null) {
                    return Optional.empty();
                }
                FluidSection fluids =
                        world.getChunkStore().getStore().getComponent(reference, FluidSection.getComponentType());
                return Optional.of(name(fluids == null ? 0 : fluids.getFluidId(x, y, z), section.get(x, y, z), id -> {
                    BlockType block = BlockType.getAssetMap().getAsset(id);
                    return block == null ? null : block.getId();
                }));
            }

            @Override
            public void set(int x, int y, int z, String block) {
                int id = BlockType.getAssetMap().getIndex(block);
                BlockOperations.setBlock(
                        world.getChunkStore(),
                        loaded.get(section(x, y, z)).join(),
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
