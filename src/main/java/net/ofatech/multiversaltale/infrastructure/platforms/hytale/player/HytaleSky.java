package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.modules.entity.component.ActiveAnimationComponent;
import com.hypixel.hytale.server.core.modules.entity.component.EntityScaleComponent;
import com.hypixel.hytale.server.core.modules.entity.component.Intangible;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityVisibilityFilter;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import org.joml.Vector3d;

/**
 * The planets and moons of open space: one entity for each body and player, seen by that player alone, never saved.
 * Not seen in game.
 */
final class HytaleSky {

    /** Whose entity this is. */
    private static final class Drawn implements Component<EntityStore> {
        private UUID player;
        private Ref<EntityStore> viewer;

        @Override
        public Component<EntityStore> clone() {
            Drawn copy = new Drawn();
            copy.player = player;
            copy.viewer = viewer;
            return copy;
        }
    }

    private final ComponentType<EntityStore, Drawn> drawn;
    private final Map<UUID, Map<String, Ref<EntityStore>>> entities = new ConcurrentHashMap<>();

    HytaleSky(ComponentRegistryProxy<EntityStore> registry) {
        drawn = registry.registerComponent(Drawn.class, Drawn::new);
        registry.registerSystem(new OnlyTheirs());
        registry.registerSystem(new Orphans());
    }

    void show(
            UUID player,
            Ref<EntityStore> viewer,
            ArchetypeChunk<EntityStore> chunk,
            int index,
            Store<EntityStore> store,
            CommandBuffer<EntityStore> commands,
            List<OpenSpace.Seen> bodies,
            boolean blocky) {
        Map<String, Ref<EntityStore>> mine = entities.get(player);
        if (mine == null) {
            if (bodies.isEmpty()) {
                return;
            }
            mine = entities.computeIfAbsent(player, who -> new ConcurrentHashMap<>());
        }
        var names = bodies.stream().map(OpenSpace.Seen::body).collect(Collectors.toSet());
        for (var entry : mine.entrySet()) {
            Ref<EntityStore> entity = entry.getValue();
            if (!names.contains(entry.getKey()) && entity.isValid() && entity.getStore() == store) {
                commands.removeEntity(entity, RemoveReason.REMOVE);
            }
        }
        mine.keySet().retainAll(names);
        var position =
                chunk.getComponent(index, TransformComponent.getComponentType()).getPosition();
        var eyes = chunk.getComponent(index, EntityTrackerSystems.EntityViewer.getComponentType());
        double farthest = bodies.stream().mapToDouble(HytaleSky::extent).max().orElse(0);
        // All drawn nearer and as much smaller for somebody who does not see so far: they look and sort the same.
        double near = near(eyes == null ? Integer.MAX_VALUE : eyes.viewRadiusBlocks, farthest);
        for (OpenSpace.Seen body : bodies) {
            Vector3d at = new Vector3d(
                    position.x() + body.offset().x() * near,
                    position.y() + body.offset().y() * near,
                    position.z() + body.offset().z() * near);
            float scale = (float) (body.radius() * near);
            Ref<EntityStore> entity = mine.get(body.body());
            ModelAsset asset = asset(body.body(), blocky);
            boolean there = entity != null && entity.isValid() && entity.getStore() == store;
            // The other style: a new entity, as the model is set when it is made.
            if (there && !drawnAs(commands, entity, asset)) {
                commands.removeEntity(entity, RemoveReason.REMOVE);
                there = false;
            }
            if (there) {
                commands.getComponent(entity, TransformComponent.getComponentType())
                        .setPosition(at);
                EntityScaleComponent size = commands.getComponent(entity, EntityScaleComponent.getComponentType());
                // Sent only when it changes enough to see.
                if (Math.abs(size.getScale() - scale) > 0.05 * size.getScale()) {
                    size.setScale(scale);
                }
            } else {
                mine.put(body.body(), spawn(player, viewer, store, commands, body, asset, at, scale));
            }
        }
        if (mine.isEmpty()) {
            entities.remove(player);
        }
    }

    /** How far from the viewer this is drawn: the star shell reaches two blocks times its number around them. */
    static double extent(OpenSpace.Seen body) {
        return body.offset().length() + (body.body().endsWith(":lower_stars") ? 2 * body.radius() : 0);
    }

    /** Also never past the sections that tick: Hytale parks a body out there and it is not seen. */
    static double near(int viewRadiusBlocks, double farthest) {
        int ticking = (ChunkTracker.MAX_HOT_LOADED_RADIUS - 1) * ChunkUtil.SIZE;
        return Math.min(1, Math.min(viewRadiusBlocks, ticking) / Math.max(1, farthest + 8));
    }

    private static boolean drawnAs(CommandBuffer<EntityStore> commands, Ref<EntityStore> entity, ModelAsset asset) {
        ModelComponent model = commands.getComponent(entity, ModelComponent.getComponentType());
        return model != null && asset.getId().equals(model.getModel().getModelAssetId());
    }

    /** A body another mod added has no picture of ours. ControlCore's recolouring would plug in on what this gives. */
    private static ModelAsset asset(String body, boolean blocky) {
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(HytaleSkyModels.of(body, blocky));
        return asset != null
                ? asset
                : ModelAsset.getAssetMap().getAsset(blocky ? HytaleSkyModels.OTHER_BLOCKY : HytaleSkyModels.OTHER);
    }

    private Ref<EntityStore> spawn(
            UUID player,
            Ref<EntityStore> viewer,
            Store<EntityStore> store,
            CommandBuffer<EntityStore> commands,
            OpenSpace.Seen body,
            ModelAsset asset,
            Vector3d at,
            float scale) {
        Drawn owner = new Drawn();
        owner.player = player;
        owner.viewer = viewer;
        Holder<EntityStore> holder = store.getRegistry().newHolder();
        holder.addComponent(
                NetworkId.getComponentType(),
                new NetworkId(store.getExternalData().takeNextNetworkId()));
        holder.addComponent(store.getRegistry().getNonSerializedComponentType(), NonSerialized.get());
        holder.addComponent(Intangible.getComponentType(), Intangible.INSTANCE);
        holder.addComponent(
                TransformComponent.getComponentType(),
                new TransformComponent(at, new Rotation3f(0, 0, (float) Math.toRadians(body.tilt()))));
        holder.addComponent(ModelComponent.getComponentType(), new ModelComponent(model(asset, body.tint())));
        holder.addComponent(EntityScaleComponent.getComponentType(), new EntityScaleComponent(scale));
        // The spin loops in the model; this is what starts it for whoever comes to see it.
        if (asset.getAnimationSetMap().containsKey("Spin")) {
            ActiveAnimationComponent spin = new ActiveAnimationComponent();
            spin.setPlayingAnimation(AnimationSlot.Status, "Spin");
            holder.addComponent(ActiveAnimationComponent.getComponentType(), spin);
        }
        holder.addComponent(drawn, owner);
        return commands.addEntity(holder, AddReason.SPAWN);
    }

    private static Model model(ModelAsset asset, String tint) {
        Model plain = Model.createUnitScaleModel(asset);
        if (tint.isEmpty()) {
            return plain;
        }
        return new Model(
                plain.getModelAssetId(),
                plain.getScale(),
                plain.getRandomAttachmentIds(),
                plain.getAttachments(),
                plain.getBoundingBox(),
                plain.getModel(),
                plain.getTexture(),
                plain.getGradientSet(),
                tint,
                plain.getEyeHeight(),
                plain.getCrouchOffset(),
                plain.getSittingOffset(),
                plain.getSleepingOffset(),
                plain.getAnimationSetMap(),
                plain.getCamera(),
                plain.getLight(),
                plain.getParticles(),
                plain.getTrails(),
                plain.getBlockCollisionEffects(),
                plain.getPhysicsValues(),
                plain.getDetailBoxes(),
                plain.getPhobia(),
                plain.getPhobiaModelAssetId());
    }

    private final class OnlyTheirs extends EntityVisibilityFilter {

        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return drawn;
        }

        @Override
        public boolean appliesTo(
                @Nonnull ArchetypeChunk<EntityStore> chunk, int index, @Nonnull CommandBuffer<EntityStore> commands) {
            return true;
        }

        @Override
        public boolean isHidden(
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                int index,
                @Nonnull Ref<EntityStore> target,
                @Nonnull CommandBuffer<EntityStore> commands) {
            Drawn owner = commands.getComponent(target, drawn);
            return owner != null && !chunk.getReferenceTo(index).equals(owner.viewer);
        }
    }

    /**
     * Takes away the entities of somebody who left the world or the server, and old bodies that come back: Hytale parks
     * one whose section does not tick yet, a new one is made for its place, and the parked one returns later.
     */
    private final class Orphans extends EntityTickingSystem<EntityStore> {

        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return drawn;
        }

        @Override
        public boolean isParallel(int chunkSize, int taskCount) {
            return false;
        }

        @Override
        public void tick(
                float seconds,
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            Drawn owner = chunk.getComponent(index, drawn);
            Ref<EntityStore> entity = chunk.getReferenceTo(index);
            var current = entities.get(owner.player);
            if (owner.viewer.isValid()
                    && owner.viewer.getStore() == store
                    && current != null
                    && current.containsValue(entity)) {
                return;
            }
            commands.removeEntity(entity, RemoveReason.REMOVE);
            entities.computeIfPresent(owner.player, (who, mine) -> {
                mine.values().remove(entity);
                return mine.isEmpty() ? null : mine;
            });
        }
    }
}
