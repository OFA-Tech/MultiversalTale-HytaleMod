package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.assetstore.event.LoadedAssetsEvent;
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
    private volatile Growth growth;
    private boolean wrapping;

    public HytaleCrops(EventRegistry events, Log log) {
        this.log = log;
        // Loaded again, or replaced by another pack or mod: put ours back over what is there now.
        events.register(LoadedAssetsEvent.class, GrowthModifierAsset.class, this::loaded);
    }

    @Override
    public synchronized void follow(Growth follow) {
        growth = follow;
        wrap();
    }

    @Override
    public synchronized void release() {
        growth = null;
        GrowthModifierAsset.getAssetStore().removeAssetPack(PACK);
    }

    private void loaded(
            LoadedAssetsEvent<String, GrowthModifierAsset, DefaultAssetMap<String, GrowthModifierAsset>> event) {
        if (event.getLoadedAssets().containsKey(RULE)) {
            synchronized (this) {
                if (growth != null) {
                    wrap();
                }
            }
        }
    }

    private void wrap() {
        if (wrapping || GrowthModifierAsset.getAssetMap().getAsset(RULE) instanceof Seasonal) {
            return;
        }
        wrapping = true;
        try {
            var store = GrowthModifierAsset.getAssetStore();
            store.removeAssetPack(PACK);
            GrowthModifierAsset below = store.getAssetMap().getAsset(RULE);
            if (below == null) {
                log.warn("Hytale has no growth rule " + RULE + ", so seasons do not change crops");
                return;
            }
            store.loadAssets(PACK, List.of(new Seasonal(below)));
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
            if (follow == null || !underTheSky(commands, section, x, y, z)) {
                return hytales;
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
            return hytales * follow.of(world.getName(), days);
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
