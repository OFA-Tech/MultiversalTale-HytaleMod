package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.assetstore.AssetRegistry;
import com.hypixel.hytale.assetstore.event.LoadedAssetsEvent;
import com.hypixel.hytale.assetstore.event.RemovedAssetsEvent;
import com.hypixel.hytale.assetstore.map.DefaultAssetMap;
import com.hypixel.hytale.builtin.adventure.farming.states.FarmingBlock;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.farming.GrowthModifierAsset;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.HeightmapColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.locks.Lock;
import net.ofatech.multiversaltale.domain.ports.game.Crops;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * Puts our own growth rule over Hytale's one for light, which the crops list. It asks the rule below it first and then
 * applies the season, so water, fertiliser and the rule itself still count. It lives only in memory. Not seen in game.
 */
public final class HytaleCrops implements Crops {

    private static final String RULE = "LightLevel";
    private static final String PACK = "ofatech.multiversaltale:seasons";

    private final Log log;
    private final SeasonalGrowth seasonal;
    private volatile Growth growth;
    private boolean wrapping;

    public HytaleCrops(EventRegistry events, Log log) {
        this.log = log;
        seasonal = new SeasonalGrowth(log);
        // Loaded again, removed, or replaced by another pack or mod: put ours back over what is there now.
        events.register(LoadedAssetsEvent.class, GrowthModifierAsset.class, this::loaded);
        events.register(RemovedAssetsEvent.class, GrowthModifierAsset.class, this::removed);
    }

    // Hytale holds ASSET_LOCK while it sends the events below, so it is the only lock here: a second one could
    // deadlock.

    @Override
    public void follow(Growth follow) {
        Lock lock = AssetRegistry.ASSET_LOCK.writeLock();
        lock.lock();
        try {
            growth = follow;
            wrap();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void release() {
        Lock lock = AssetRegistry.ASSET_LOCK.writeLock();
        lock.lock();
        try {
            growth = null;
            GrowthModifierAsset.getAssetStore().removeAssetPack(PACK);
        } finally {
            lock.unlock();
        }
    }

    private void loaded(
            LoadedAssetsEvent<String, GrowthModifierAsset, DefaultAssetMap<String, GrowthModifierAsset>> event) {
        if (event.getLoadedAssets().containsKey(RULE)) {
            rewrap();
        }
    }

    private void removed(
            RemovedAssetsEvent<String, GrowthModifierAsset, DefaultAssetMap<String, GrowthModifierAsset>> event) {
        if (event.getRemovedAssets().contains(RULE)) {
            rewrap();
        }
    }

    private void rewrap() {
        Lock lock = AssetRegistry.ASSET_LOCK.writeLock();
        lock.lock();
        try {
            if (growth != null) {
                wrap();
            }
        } finally {
            lock.unlock();
        }
    }

    private void wrap() {
        if (wrapping) {
            return;
        }
        wrapping = true;
        try {
            var store = GrowthModifierAsset.getAssetStore();
            var rules = store.getAssetMap();
            GrowthModifierAsset active = rules.getAsset(RULE);
            if (active == null) {
                log.warn("Hytale has no growth rule " + RULE + ", so seasons do not change crops");
                return;
            }
            Seasonal ours = active instanceof Seasonal found ? found : null;
            var step = SeasonalGrowth.step(
                    active, ours != null, ours == null ? null : ours.below, rules.getAsset(PACK, RULE));
            if (step == SeasonalGrowth.Step.KEEP) {
                return;
            }
            if (step != SeasonalGrowth.Step.LOAD) {
                store.removeAssetPack(PACK);
            }
            if (step != SeasonalGrowth.Step.TAKE_OUT) {
                // Loading over our own entry replaces it, so what lies under it is what we wrap.
                GrowthModifierAsset below =
                        step == SeasonalGrowth.Step.LOAD ? rules.getAsset(PACK, RULE) : rules.getAsset(RULE);
                if (below != null) {
                    store.loadAssets(PACK, List.of(new Seasonal(below)));
                }
            }
        } catch (RuntimeException e) {
            log.error("Seasons do not change crops: Hytale's growth rule could not be replaced", e);
        } finally {
            wrapping = false;
        }
    }

    private final class Seasonal extends GrowthModifierAsset {

        private final GrowthModifierAsset below;

        private Seasonal(GrowthModifierAsset below) {
            super(below.getId());
            this.below = below;
            this.modifier = below.getModifier();
        }

        @Override
        public double getCurrentGrowthMultiplier(
                CommandBuffer<ChunkStore> commands,
                Ref<ChunkStore> section,
                Ref<ChunkStore> block,
                int x,
                int y,
                int z,
                boolean initialTick) {
            double hytales = below.getCurrentGrowthMultiplier(commands, section, block, x, y, z, initialTick);
            Growth follow = growth;
            return follow == null
                    ? hytales
                    : seasonal.of(hytales, () -> season(follow, commands, section, block, x, y, z));
        }

        private double season(
                Growth follow,
                CommandBuffer<ChunkStore> commands,
                Ref<ChunkStore> section,
                Ref<ChunkStore> block,
                int x,
                int y,
                int z) {
            if (!underTheSky(commands, section, x, y, z)) {
                return 1;
            }
            World world = commands.getExternalData().getWorld();
            FarmingBlock crop = commands.getComponent(block, FarmingBlock.getComponentType());
            Instant grown = crop == null ? null : crop.getLastTickGameTime();
            Instant now = world.getEntityStore()
                    .getStore()
                    .getResource(WorldTimeResource.getResourceType())
                    .getGameTime();
            double days = grown == null
                    ? 0
                    : (now.getEpochSecond() - grown.getEpochSecond()) / (double) WorldTimeResource.SECONDS_PER_DAY;
            return follow.of(world.getName(), days);
        }

        /** Where rain reaches the block, as Hytale's water rule asks it. */
        private boolean underTheSky(CommandBuffer<ChunkStore> commands, Ref<ChunkStore> section, int x, int y, int z) {
            ChunkSection chunk = commands.getComponent(section, ChunkSection.getComponentType());
            if (chunk == null
                    || chunk.getChunkColumnReference() == null
                    || !chunk.getChunkColumnReference().isValid()) {
                return false;
            }
            HeightmapColumn heights =
                    commands.getComponent(chunk.getChunkColumnReference(), HeightmapColumn.getComponentType());
            return heights != null && heights.getHeight(x, z) <= ChunkUtil.worldCoordFromLocalCoord(chunk.getY(), y);
        }
    }
}
