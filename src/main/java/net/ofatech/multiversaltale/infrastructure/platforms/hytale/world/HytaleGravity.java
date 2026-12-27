package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Archetype;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.component.system.StoreSystem;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.OpenCustomUIInteraction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.GravityBlocks;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;
import org.joml.Vector3i;

public final class HytaleGravity implements GravityBlocks {
    private static final String ITEM = "MT_Gravity_Generator";
    private final JavaPlugin plugin;
    private final Map<Ref<ChunkStore>, Spot> live = new ConcurrentHashMap<>();
    private final Map<GravityPage, String> pages = new ConcurrentHashMap<>();
    private ComponentType<ChunkStore, Block> type;

    public HytaleGravity(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void connect(Rules rules) {
        var chunks = plugin.getChunkStoreRegistry();
        type = chunks.registerComponent(Block.class, "MultiversalTaleGravityGenerator", Block.CODEC);
        chunks.registerSystem(new RefSystem<ChunkStore>() {
            @Override
            public Query<ChunkStore> getQuery() {
                return Query.and(type, BlockModule.BlockStateInfo.getComponentType());
            }

            @Override
            public void onEntityAdded(
                    Ref<ChunkStore> ref, AddReason reason, Store<ChunkStore> store, CommandBuffer<ChunkStore> buffer) {
                var info = buffer.getComponent(ref, BlockModule.BlockStateInfo.getComponentType());
                var grid = ChunkGrid.getParentChunkGrid(buffer, info.getSectionRef());
                Vector3i at = new Vector3i();
                if (grid == null || !grid.isMainChunkGrid() || !info.fillWorldPos(buffer, at)) {
                    return;
                }
                var section = buffer.getComponent(info.getSectionRef(), BlockSection.getComponentType());
                BlockType asset =
                        section == null ? null : BlockType.getAssetMap().getAsset(section.get(at.x, at.y, at.z));
                if (asset == null
                        || asset.getItem() == null
                        || !ITEM.equals(asset.getItem().getId())) {
                    return;
                }
                Spot spot = spot(store.getExternalData().getWorld().getName(), at);
                Block block = buffer.getComponent(ref, type);
                if (reason == AddReason.SPAWN) {
                    block.on = false;
                    info.markNeedsSaving(buffer);
                }
                live.put(ref, spot);
                rules.load(spot, block.on);
            }

            @Override
            public void onEntityRemove(
                    Ref<ChunkStore> ref,
                    RemoveReason reason,
                    Store<ChunkStore> store,
                    CommandBuffer<ChunkStore> buffer) {
                Spot spot = live.remove(ref);
                if (spot == null) {
                    return;
                }
                rules.unload(spot);
            }
        });
        chunks.registerSystem(new TickingSystem<ChunkStore>() {
            @Override
            public void tick(float seconds, int systemIndex, Store<ChunkStore> store) {
                String world = store.getExternalData().getWorld().getName();
                rules.tick(world);
                pages.forEach((page, here) -> {
                    if (world.equals(here)) {
                        page.refresh();
                    }
                });
            }
        });
        chunks.registerSystem(new StoreSystem<ChunkStore>() {
            @Override
            public void onSystemAddedToStore(Store<ChunkStore> store) {}

            @Override
            public void onSystemRemovedFromStore(Store<ChunkStore> store) {
                String world = store.getExternalData().getWorld().getName();
                pages.values().removeIf(world::equals);
                rules.worldClosed(world);
            }
        });
        plugin.getEntityStoreRegistry()
                .registerSystem(new EntityEventSystem<EntityStore, PlaceBlockEvent>(PlaceBlockEvent.class) {
                    @Override
                    public Query<EntityStore> getQuery() {
                        return Archetype.empty();
                    }

                    @Override
                    public void handle(
                            int index,
                            ArchetypeChunk<EntityStore> chunk,
                            Store<EntityStore> store,
                            CommandBuffer<EntityStore> buffer,
                            PlaceBlockEvent event) {
                        if (event.getItemInHand() != null
                                && ITEM.equals(event.getItemInHand().getItemId())
                                && (!event.getChunkGrid().isMainChunkGrid()
                                        || !rules.mayPlace(spot(
                                                store.getExternalData()
                                                        .getWorld()
                                                        .getName(),
                                                event.getTargetBlock())))) {
                            event.setCancelled(true);
                            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
                            if (player != null) {
                                player.sendMessage(com.hypixel.hytale.server.core.Message.translation(
                                        "multiversaltale.gravity.place"));
                            }
                        }
                    }
                });
        OpenCustomUIInteraction.registerBlockEntityCustomPage(
                plugin, GravityPage.class, "MultiversalTale_GravityGenerator", (player, ref) -> {
                    Spot at = live.get(ref);
                    return at == null
                            ? null
                            : new GravityPage(player, at, rules, page -> pages.put(page, at.world()), pages::remove);
                });
    }

    @Override
    public boolean save(Spot at, boolean on) {
        var world = Universe.get().getWorld(at.world());
        var ref = world == null ? null : BlockModule.getBlockEntity(world, (int) at.x(), (int) at.y(), (int) at.z());
        if (ref == null || !at.equals(live.get(ref))) {
            return false;
        }
        var store = ref.getStore();
        Block block = store.getComponent(ref, type);
        if (block == null) {
            return false;
        }
        block.on = on;
        store.getComponent(ref, BlockModule.BlockStateInfo.getComponentType()).markNeedsSaving(store);
        return true;
    }

    @Override
    public CompletableFuture<Result<Void>> onWorld(Spot block, Supplier<Result<Void>> action) {
        var world = Universe.get().getWorld(block.world());
        if (world == null) {
            return CompletableFuture.completedFuture(
                    Result.failure(Error.notFound("Gravity.Unavailable", "The world is not loaded")));
        }
        return world.isInThread()
                ? CompletableFuture.completedFuture(action.get())
                : CompletableFuture.supplyAsync(action, world);
    }

    private static Spot spot(String world, Vector3i at) {
        return new Spot(world, at.x, at.y, at.z);
    }

    public static final class Block implements Component<ChunkStore> {
        static final BuilderCodec<Block> CODEC = BuilderCodec.builder(Block.class, Block::new)
                .append(new KeyedCodec<>("On", Codec.BOOLEAN), (block, on) -> block.on = on, block -> block.on)
                .add()
                .build();
        private boolean on;

        @Override
        public Block clone() {
            Block copy = new Block();
            copy.on = on;
            return copy;
        }
    }
}
