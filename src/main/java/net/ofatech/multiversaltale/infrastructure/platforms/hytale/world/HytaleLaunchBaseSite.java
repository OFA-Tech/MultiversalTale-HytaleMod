package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BasePlan;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseSite;

/** Reads and sets the blocks of a launch base, on the world's thread. Not seen in game. */
public final class HytaleLaunchBaseSite implements LaunchBaseSite {

    @Override
    public OptionalInt heading(PlayerId player) {
        PlayerRef found = Universe.get().getPlayer(player.value());
        if (found == null) {
            return OptionalInt.empty();
        }
        double quarters = found.getHeadRotation().yaw() / (Math.PI / 2);
        return OptionalInt.of(Math.floorMod((int) Math.round(quarters), 4));
    }

    @Override
    public boolean mainWorld(String world) {
        World main = Universe.get().getDefaultWorld();
        return main != null && main.getName().equals(world);
    }

    @Override
    public CompletableFuture<Optional<Map<Cell, Block>>> read(String name, Collection<Cell> cells) {
        Map<Cell, Block> found = new HashMap<>();
        return each(name, List.copyOf(cells), (at, cell) -> found.put(cell, block(at, cell)))
                .thenApply(done -> done ? Optional.of(found) : Optional.empty());
    }

    @Override
    public CompletableFuture<Boolean> build(String name, List<BasePlan.Part> parts, int facing) {
        Map<Cell, String> blocks = new HashMap<>();
        // The door's second cell is filled by Hytale together with the first.
        List<Cell> cells = parts.stream()
                .filter(part -> !part.rest())
                .map(part -> {
                    blocks.put(part.part(), part.block());
                    return part.part();
                })
                .toList();
        int rotation = RotationTuple.of(Rotation.VALUES[facing], Rotation.None, Rotation.None)
                .index();
        return each(name, cells, (at, cell) -> set(at, cell, blocks.get(cell), rotation));
    }

    @Override
    public CompletableFuture<Boolean> empty(String name, List<Cell> cells) {
        return each(name, cells, (at, cell) -> set(at, cell, BlockType.EMPTY_KEY, RotationTuple.NONE_INDEX));
    }

    private record At(
            World world,
            com.hypixel.hytale.component.Ref<com.hypixel.hytale.server.core.universe.world.storage.ChunkStore>
                    section) {}

    /** One cell after the other; false if the world is not open or anything failed. */
    private static CompletableFuture<Boolean> each(String name, List<Cell> cells, BiConsumer<At, Cell> work) {
        World world = Universe.get().getWorld(name);
        if (world == null) {
            return CompletableFuture.completedFuture(false);
        }
        CompletableFuture<Void> all = CompletableFuture.completedFuture(null);
        for (Cell cell : cells) {
            all = all.thenCompose(before -> world.getChunkStore()
                    .getChunkSectionReferenceAsync(
                            ChunkUtil.chunkCoordinate(cell.x()),
                            ChunkUtil.chunkCoordinate(cell.y()),
                            ChunkUtil.chunkCoordinate(cell.z()),
                            GetChunkFlags.HIGH_PRIORITY)
                    .thenAcceptAsync(
                            section -> {
                                if (section == null) {
                                    throw new IllegalStateException("The base's blocks could not be loaded");
                                }
                                work.accept(new At(world, section), cell);
                            },
                            world));
        }
        return all.thenApply(done -> true).exceptionally(failed -> false);
    }

    private static Block block(At at, Cell cell) {
        var store = at.world().getChunkStore().getStore();
        BlockSection blocks = store.getComponent(at.section(), BlockSection.getComponentType());
        int id = blocks.get(cell.x(), cell.y(), cell.z());
        FluidSection fluids = store.getComponent(at.section(), FluidSection.getComponentType());
        if (id == BlockType.EMPTY_ID) {
            boolean wet = fluids != null && fluids.getFluidId(cell.x(), cell.y(), cell.z()) != 0;
            return new Block(wet ? "Fluid" : "", false);
        }
        BlockType type = BlockType.getAssetMap().getAsset(id);
        var item = type.getItem();
        return new Block(item == null ? type.getId() : item.getId(), type.getMaterial() == BlockMaterial.Solid);
    }

    private static void set(At at, Cell cell, String block, int rotation) {
        int id = BlockType.getAssetMap().getIndex(block);
        BlockOperations.setBlock(
                at.world().getChunkStore(),
                at.section(),
                cell.x(),
                cell.y(),
                cell.z(),
                id,
                BlockType.getAssetMap().getAsset(id),
                rotation,
                FillerBlockUtil.NO_FILLER,
                SetBlockSettings.NONE);
    }
}
