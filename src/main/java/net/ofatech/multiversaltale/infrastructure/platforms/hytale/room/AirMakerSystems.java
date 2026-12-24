package net.ofatech.multiversaltale.infrastructure.platforms.hytale.room;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Archetype;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.component.system.StoreSystem;
import com.hypixel.hytale.component.system.WorldEventSystem;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerRules;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.mapping.Messages;
import org.joml.Vector3i;

/** Connects Hytale's blocks to our rules. Machines on grids that move are left out until ships have rooms. */
final class AirMakerSystems {

    private AirMakerSystems() {}

    /** Notices the machines when they appear and go, whatever caused it. */
    static final class Presence extends RefSystem<ChunkStore> {

        private final ComponentType<ChunkStore, AirMakerBlock> type;
        private final ResourceType<ChunkStore, AirMakerWorld> worlds;
        private final AirMakerRules rules;

        Presence(
                ComponentType<ChunkStore, AirMakerBlock> type,
                ResourceType<ChunkStore, AirMakerWorld> worlds,
                AirMakerRules rules) {
            this.type = type;
            this.worlds = worlds;
            this.rules = rules;
        }

        @Override
        public Query<ChunkStore> getQuery() {
            return Query.and(type, BlockModule.BlockStateInfo.getComponentType());
        }

        @Override
        public void onEntityAdded(
                Ref<ChunkStore> ref, AddReason reason, Store<ChunkStore> store, CommandBuffer<ChunkStore> buffer) {
            AirMakerBlock block = buffer.getComponent(ref, type);
            var info = buffer.getComponent(ref, BlockModule.BlockStateInfo.getComponentType());
            Vector3i at = new Vector3i();
            if (!info.fillWorldPos(buffer, at)) {
                return;
            }
            Cell cell = cell(at);
            AirMakerWorld world = buffer.getResource(worlds);
            world.machines.put(ref, cell);
            if (reason == AddReason.LOAD) {
                rules.load(world(store), cell, block.owner(), block.room(), block.runByMod());
                return;
            }
            Optional<PlayerId> owner = Optional.ofNullable(world.placing.remove(cell));
            block.own(owner);
            block.save(SavedRoom.NEW);
            info.markNeedsSaving(buffer);
            rules.placed(world(store), cell, owner, block.runByMod());
        }

        @Override
        public void onEntityRemove(
                Ref<ChunkStore> ref, RemoveReason reason, Store<ChunkStore> store, CommandBuffer<ChunkStore> buffer) {
            Cell cell = buffer.getResource(worlds).machines.remove(ref);
            if (cell == null) {
                return;
            }
            if (reason == RemoveReason.UNLOAD) {
                rules.unload(world(store), cell);
            } else {
                rules.broken(world(store), cell);
            }
        }

        private static String world(Store<ChunkStore> store) {
            return store.getExternalData().getWorld().getName();
        }
    }

    static final class Ticking extends TickingSystem<ChunkStore> {

        private final ResourceType<ChunkStore, AirMakerWorld> worlds;
        private final AirMakerRules rules;

        Ticking(ResourceType<ChunkStore, AirMakerWorld> worlds, AirMakerRules rules) {
            this.worlds = worlds;
            this.rules = rules;
        }

        @Override
        public void tick(float seconds, int systemIndex, Store<ChunkStore> store) {
            AirMakerWorld world = store.getResource(worlds);
            world.placing.clear();
            ChunkStore chunks = store.getExternalData();
            rules.tick(chunks.getWorld().getName(), world.blocks(chunks));
        }
    }

    /** Hytale keeps the name of a world taken until this is over, so it never hits a newer world. */
    static final class Closing extends StoreSystem<ChunkStore> {

        private final AirMakerRules rules;

        Closing(AirMakerRules rules) {
            this.rules = rules;
        }

        @Override
        public void onSystemAddedToStore(Store<ChunkStore> store) {}

        @Override
        public void onSystemRemovedFromStore(Store<ChunkStore> store) {
            rules.closed(store.getExternalData().getWorld().getName());
        }
    }

    /** Refuses in chat what the rules do not allow. */
    record Guard(
            ComponentType<ChunkStore, AirMakerBlock> type,
            ResourceType<ChunkStore, AirMakerWorld> worlds,
            AirMakerRules rules) {

        /** @param player who does it, or null if it is no player */
        boolean refusesBreak(Store<EntityStore> store, ChunkGrid grid, Vector3i at, PlayerRef player) {
            return grid.isMainChunkGrid()
                    && refused(
                            player,
                            rules.whyNotBreak(
                                    store.getExternalData().getWorld().getName(),
                                    cell(at),
                                    Optional.ofNullable(player).map(Guard::id)));
        }

        boolean refusesPlace(Store<EntityStore> store, PlaceBlockEvent event, PlayerRef player) {
            if (refusesBreak(store, event.getChunkGrid(), event.getTargetBlock(), player)) {
                return true;
            }
            if (player == null
                    || !event.getChunkGrid().isMainChunkGrid()
                    || event.getItemInHand() == null
                    || !isMachine(event.getItemInHand().getItemId())) {
                return false;
            }
            if (refused(player, rules.whyNotPlace(id(player)))) {
                return true;
            }
            store.getExternalData()
                    .getWorld()
                    .getChunkStore()
                    .getStore()
                    .getResource(worlds)
                    .placing
                    .put(cell(event.getTargetBlock()), id(player));
            return false;
        }

        /** Also true for the machines of other mods. */
        private boolean isMachine(String item) {
            Item found = Item.getAssetMap().getAsset(item);
            BlockType block = found == null || !found.hasBlockType()
                    ? null
                    : BlockType.getAssetMap().getAsset(found.getBlockId());
            return block != null
                    && block.getBlockEntity() != null
                    && block.getBlockEntity().getComponent(type) != null;
        }

        private static boolean refused(PlayerRef player, Optional<String> why) {
            if (player != null) {
                why.ifPresent(text -> player.sendMessage(Messages.error(text)));
            }
            return why.isPresent();
        }

        private static PlayerId id(PlayerRef player) {
            return PlayerId.of(player.getUuid());
        }
    }

    static final class Breaking extends EntityEventSystem<EntityStore, BreakBlockEvent> {

        private final Guard guard;

        Breaking(Guard guard) {
            super(BreakBlockEvent.class);
            this.guard = guard;
        }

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
                BreakBlockEvent event) {
            if (guard.refusesBreak(store, event.getChunkGrid(), event.getTargetBlock(), player(chunk, index))) {
                event.setCancelled(true);
            }
        }
    }

    /** Refusing the break alone is not enough: Hytale would still drop the item. */
    static final class Damaging extends EntityEventSystem<EntityStore, DamageBlockEvent> {

        private final Guard guard;

        Damaging(Guard guard) {
            super(DamageBlockEvent.class);
            this.guard = guard;
        }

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
                DamageBlockEvent event) {
            if (guard.refusesBreak(store, event.getChunkGrid(), event.getTargetBlock(), player(chunk, index))) {
                event.setCancelled(true);
            }
        }
    }

    /** Damage that nobody caused, such as some explosions. The break that follows it cannot be refused. */
    static final class DamagingByNobody extends WorldEventSystem<EntityStore, DamageBlockEvent> {

        private final Guard guard;

        DamagingByNobody(Guard guard) {
            super(DamageBlockEvent.class);
            this.guard = guard;
        }

        @Override
        public void handle(Store<EntityStore> store, CommandBuffer<EntityStore> buffer, DamageBlockEvent event) {
            if (guard.refusesBreak(store, event.getChunkGrid(), event.getTargetBlock(), null)) {
                event.setCancelled(true);
            }
        }
    }

    /** Placing over a machine would remove it, so that is refused too. */
    static final class Placing extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

        private final Guard guard;

        Placing(Guard guard) {
            super(PlaceBlockEvent.class);
            this.guard = guard;
        }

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
            if (guard.refusesPlace(store, event, player(chunk, index))) {
                event.setCancelled(true);
            }
        }
    }

    private static PlayerRef player(ArchetypeChunk<EntityStore> chunk, int index) {
        return chunk.getComponent(index, PlayerRef.getComponentType());
    }

    private static Cell cell(Vector3i at) {
        return new Cell(at.x, at.y, at.z);
    }
}
