package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.SystemGroup;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefChangeSystem;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.component.system.tick.DelayedEntitySystem;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.protocol.DrawType;
import com.hypixel.hytale.protocol.Opacity;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.asset.type.gameplay.respawn.HomeOrSpawnPoint;
import com.hypixel.hytale.server.core.asset.type.gameplay.respawn.WorldSpawnPoint;
import com.hypixel.hytale.server.core.asset.type.particle.config.ParticleSystem;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.LivingEntity;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.BreathingComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageSystems;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.gamemode.GameModeTypes;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entity.teleport.TeleportRecord;
import com.hypixel.hytale.server.core.modules.entity.teleport.TeleportSystems;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.StatChangeDirection;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.HeightmapColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.TargetUtil;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.danger.SuitKinds;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import org.joml.Vector3d;

public final class HytaleBodies implements Bodies {

    /** The kind of damage that armour and resistances do not stop, as with choking. */
    static final String UNARMOURED = "Environment";

    private static final String PASSED_OUT = "MT_Passed_Out";
    private static final String FROSTBITE = "MT_Frostbite";
    private static final String HEAT_BURN = "MT_Heat_Burn";

    /** Blocks. */
    private static final double SHADE_REACH = 64;

    /** Blocks from the head to each side. */
    private static final int ARM_REACH = 4;

    private final ComponentRegistryProxy<EntityStore> registry;
    private final List<Consumer<LivingBody>> turns = new CopyOnWriteArrayList<>();

    /** Whose healing we stopped, so we never end a stop that something else asked for. */
    private final Set<UUID> notHealing = ConcurrentHashMap.newKeySet();

    private final List<Consumer<PlayerId>> revived = new CopyOnWriteArrayList<>();

    private final List<Consumer<PlayerId>> departed = new CopyOnWriteArrayList<>();

    private record ChosenLanding(Ref<EntityStore> entity, Spot target) {}

    private static final StackWalker TELEPORT_CALLER =
            StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private final Map<UUID, ChosenLanding> landings = new ConcurrentHashMap<>();
    private final Set<UUID> haunting = ConcurrentHashMap.newKeySet();
    /** Players whose feet-fluid read already failed, so the error is logged once. */
    private final Set<UUID> feetInWaterFailed = ConcurrentHashMap.newKeySet();

    private final Failures failures = new Failures();
    private final Log log;
    private final SuitKinds suits;
    private final Shipped shipped;

    public HytaleBodies(ComponentRegistryProxy<EntityStore> registry, SuitKinds suits, Log log) {
        this.suits = suits;
        this.log = log;
        this.registry = registry;
        shipped = new Shipped(name -> ParticleSystem.getAssetMap().getAsset(name) != null, log);
    }

    @Override
    public void everySecond(Consumer<LivingBody> turn) {
        // One system for all of them: Hytale refuses a second system of the same class.
        if (turns.isEmpty()) {
            registry.registerSystem(new Turns());
        }
        turns.add(turn);
    }

    @Override
    public void forget(PlayerId player) {
        failures.forget(player);
        clearLanding(player.value());
    }

    @Override
    public void onRevived(Consumer<PlayerId> listener) {
        if (revived.isEmpty()) {
            registry.registerSystem(new Revivals());
            registry.registerSystem(new RespawnTeleports());
        }
        revived.add(listener);
    }

    @Override
    public void onWorldLeft(Consumer<PlayerId> listener) {
        // Hytale refuses a second system of the same class, so one system tells every listener.
        if (departed.isEmpty()) {
            registry.registerSystem(new Departures());
        }
        departed.add(listener);
    }

    private final class Departures extends RefSystem<EntityStore> {
        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }

        @Override
        public void onEntityAdded(
                Ref<EntityStore> ref,
                AddReason reason,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> commands) {}

        @Override
        public void onEntityRemove(
                Ref<EntityStore> ref,
                RemoveReason reason,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> commands) {
            PlayerRef player = store.getComponent(ref, PlayerRef.getComponentType());
            if (player != null) {
                clearLanding(player.getUuid());
                departed.forEach(one -> one.accept(PlayerId.of(player.getUuid())));
            }
        }
    }

    /** Set while this player's death is turned into a ghost. */
    void haunting(UUID player, boolean now) {
        if (now) {
            haunting.add(player);
        } else {
            haunting.remove(player);
        }
    }

    void revived(UUID player) {
        PlayerId id = PlayerId.of(player);
        try {
            revived.forEach(one -> one.accept(id));
        } finally {
            clearLanding(player);
        }
    }

    void clearLanding(UUID player) {
        landings.remove(player);
    }

    @Override
    public Optional<Spot> ownBedLanding(PlayerId player) {
        ChosenLanding landing = landings.get(player.value());
        if (landing == null || !landing.entity().isValid()) {
            return Optional.empty();
        }
        var entity = landing.entity();
        var store = entity.getStore();
        var world = store.getExternalData().getWorld();
        var target = landing.target();
        if (!world.getName().equals(target.world())) {
            return Optional.empty();
        }
        var data = store.getComponent(entity, Player.getComponentType());
        if (data == null) {
            throw new IllegalStateException("The respawned player has no Player component");
        }
        var saved = data.getPlayerConfigData().getPerWorldData().get(target.world());
        return saved != null && BedLanding.matchesAny(target, saved.getRespawnPoints())
                ? Optional.of(target)
                : Optional.empty();
    }

    @Override
    public void refreshRespawnBreathing(PlayerId player) {
        ChosenLanding landing = landings.get(player.value());
        if (landing != null && landing.entity().isValid()) {
            var entity = landing.entity();
            HytaleBreathing.forget(entity.getStore().getComponent(entity, BreathingComponent.getComponentType()));
        }
    }

    private final class RespawnTeleports extends RefChangeSystem<EntityStore, Teleport> {
        @Override
        public ComponentType<EntityStore, Teleport> componentType() {
            return Teleport.getComponentType();
        }

        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }

        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.BEFORE, TeleportSystems.PlayerMoveSystem.class));
        }

        @Override
        public void onComponentAdded(
                Ref<EntityStore> ref,
                Teleport teleport,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> commands) {
            try {
                if (teleport.getWorld() != null) {
                    return;
                }
                // 0.8.3 provides no teleport cause. The native controllers add this component directly to Store.
                // Fail closed if that call path changes; unrelated teleports supply no bed landing.
                boolean nativeRespawn = TELEPORT_CALLER.walk(
                        frames -> frames.dropWhile(frame -> frame.getDeclaringClass() != Store.class)
                                .dropWhile(frame -> frame.getDeclaringClass() == Store.class)
                                .findFirst()
                                .map(frame -> frame.getDeclaringClass() == HomeOrSpawnPoint.class
                                        || frame.getDeclaringClass() == WorldSpawnPoint.class)
                                .orElse(false));
                if (nativeRespawn) {
                    PlayerRef player = store.getComponent(ref, PlayerRef.getComponentType());
                    var target = teleport.getPosition();
                    landings.put(
                            player.getUuid(),
                            new ChosenLanding(
                                    ref,
                                    new Spot(
                                            store.getExternalData().getWorld().getName(),
                                            target.x(),
                                            target.y(),
                                            target.z())));
                }
            } catch (Throwable e) {
                failures.report(log, "respawn landing", "Could not read Hytale's chosen respawn landing", e);
            }
        }

        @Override
        public void onComponentSet(
                Ref<EntityStore> ref,
                Teleport before,
                Teleport after,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> commands) {}

        @Override
        public void onComponentRemoved(
                Ref<EntityStore> ref,
                Teleport teleport,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> commands) {}
    }

    private final class Revivals extends RefChangeSystem<EntityStore, DeathComponent> {

        @Override
        public ComponentType<EntityStore, DeathComponent> componentType() {
            return DeathComponent.getComponentType();
        }

        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }

        @Override
        public void onComponentAdded(
                @Nonnull Ref<EntityStore> ref,
                @Nonnull DeathComponent death,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            PlayerRef player = store.getComponent(ref, PlayerRef.getComponentType());
            if (player != null) {
                clearLanding(player.getUuid());
            }
        }

        @Override
        public void onComponentSet(
                @Nonnull Ref<EntityStore> ref,
                @Nullable DeathComponent before,
                @Nonnull DeathComponent after,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {}

        @Override
        public void onComponentRemoved(
                @Nonnull Ref<EntityStore> ref,
                @Nonnull DeathComponent death,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            try {
                PlayerRef player = store.getComponent(ref, PlayerRef.getComponentType());
                // Becoming a ghost also removes the death; that player has not come back.
                if (player != null && !haunting.contains(player.getUuid())) {
                    revived(player.getUuid());
                }
            } catch (Throwable e) {
                // Nothing gets out: this runs inside Hytale's own change of the player.
                failures.report(log, "revived", "A risen player could not be noted", e);
            }
        }
    }

    private final class Turns extends DelayedEntitySystem<EntityStore> {

        Turns() {
            super(1);
        }

        @Override
        public SystemGroup<EntityStore> getGroup() {
            return DamageModule.get().getGatherDamageGroup();
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(
                    PlayerRef.getComponentType(),
                    TransformComponent.getComponentType(),
                    HeadRotation.getComponentType(),
                    EntityStatMap.getComponentType(),
                    EffectControllerComponent.getComponentType());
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
            // Read before anything that can fail: it is what the failures below are kept under.
            PlayerRef ref = chunk.getComponent(index, PlayerRef.getComponentType());
            String who = ref == null ? "?" : String.valueOf(ref.getUuid());
            HytaleBody body;
            try {
                body = new HytaleBody(index, chunk, store, commands);
                failures.worked("body " + who);
            } catch (Throwable e) {
                failures.report(log, "body " + who, "A player's turn failed", e);
                return;
            }
            // Each by itself: a fault of one, maybe another mod's, does not cost the others their turn.
            for (int i = 0; i < turns.size(); i++) {
                String what = "turn " + i + " " + who;
                try {
                    turns.get(i).accept(body);
                    failures.worked(what);
                } catch (Throwable e) {
                    failures.report(log, what, "A player's turn failed", e);
                }
            }
        }
    }

    private final class HytaleBody implements LivingBody {

        private final int index;

        private final ArchetypeChunk<EntityStore> chunk;
        private final Store<EntityStore> store;
        private final CommandBuffer<EntityStore> commands;
        private final Ref<EntityStore> entity;
        private final UUID player;
        private final EntityStatMap stats;
        private final EffectControllerComponent effects;

        HytaleBody(
                int index,
                ArchetypeChunk<EntityStore> chunk,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> commands) {
            this.chunk = chunk;
            this.store = store;
            this.commands = commands;
            this.index = index;
            entity = chunk.getReferenceTo(index);
            player = chunk.getComponent(index, PlayerRef.getComponentType()).getUuid();
            stats = chunk.getComponent(index, EntityStatMap.getComponentType());
            effects = chunk.getComponent(index, EffectControllerComponent.getComponentType());
        }

        @Override
        public PlayerId player() {
            return PlayerId.of(player);
        }

        @Override
        public Spot head() {
            var eyes = TargetUtil.getLook(entity, store).getPosition();
            return new Spot(store.getExternalData().getWorld().getName(), eyes.x(), eyes.y(), eyes.z());
        }

        @Override
        public boolean headInAir() {
            long found = LivingEntity.getPackedMaterialAndFluidAtBreathingHeight(entity, store);
            return BlockMaterial.VALUES[MathUtil.unpackLeft(found)] == BlockMaterial.Empty
                    && MathUtil.unpackRight(found) == Fluid.EMPTY_ID;
        }

        @Override
        public boolean feetInWater() {
            try {
                var transform = chunk.getComponent(index, TransformComponent.getComponentType());
                var position = transform.getPosition();
                var world = store.getExternalData().getWorld();
                if (world == null || !world.isAlive()) {
                    return false;
                }
                SectionReader reader = new SectionReader(world.getChunkStore());
                int x = MathUtil.floor(position.x());
                int y = MathUtil.floor(position.y());
                int z = MathUtil.floor(position.z());
                int fluidId = reader.getFluidId(x, y, z);
                if (fluidId == Fluid.EMPTY_ID) {
                    return false;
                }
                Fluid fluid = Fluid.getAssetMap().getAsset(fluidId);
                return fluid != null && HytaleFluids.isWater(fluid.getId());
            } catch (RuntimeException t) {
                if (feetInWaterFailed.add(player)) {
                    log.error("Could not read the fluid under a player's feet", t);
                }
                return false;
            }
        }

        @Override
        public Optional<String> biome() {
            return Optional.ofNullable(chunk.getComponent(index, PlayerRef.getComponentType())
                    .getWorldMapTracker()
                    .getCurrentBiomeName());
        }

        @Override
        public boolean dead() {
            // A ghost counts as dead: no dangers, gas, drift or calls.
            return chunk.getArchetype().contains(DeathComponent.getComponentType())
                    || HytaleGhosts.MODE.equals(GameModeTypes.getCurrentTypeId(chunk.getReferenceTo(index), store));
        }

        @Override
        public boolean inWorldDeathMode() {
            String mode = store.getExternalData().getWorld().getGameModeTypeOnDeath();
            return mode != null && mode.equals(GameModeTypes.getCurrentTypeId(chunk.getReferenceTo(index), store));
        }

        @Override
        public boolean canBeHurt() {
            return !chunk.getArchetype().contains(Invulnerable.getComponentType());
        }

        @Override
        public Optional<Vec> toSun() {
            WorldTimeResource time = store.getResource(WorldTimeResource.getResourceType());
            if (time.getSunlightFactor() <= 0) {
                return Optional.empty();
            }
            // The direction Hytale draws shadows with, which is never flatter than 45 degrees.
            var light = time.getSunDirection();
            return Optional.of(new Vec(-light.x(), -light.y(), -light.z()).withLength(1));
        }

        @Override
        public boolean blockTowards(Vec direction) {
            Spot head = head();
            return TargetUtil.getTargetBlock(
                            store.getExternalData().getWorld().getChunkStore(),
                            (block, fluid) -> stopsLight(block),
                            head.x(),
                            head.y(),
                            head.z(),
                            direction.x(),
                            direction.y(),
                            direction.z(),
                            SHADE_REACH)
                    != null;
        }

        @Override
        public boolean blockInReach() {
            Spot head = head();
            int x = MathUtil.floor(head.x());
            int y = MathUtil.floor(head.y());
            int z = MathUtil.floor(head.z());
            var blocks = new SectionReader(store.getExternalData().getWorld().getChunkStore()).sectionCursor();
            for (int dx = -ARM_REACH; dx <= ARM_REACH; dx++) {
                for (int dz = -ARM_REACH; dz <= ARM_REACH; dz++) {
                    for (int dy = -ARM_REACH; dy <= ARM_REACH; dy++) {
                        blocks.moveTo(x + dx, y + dy, z + dz);
                        if (blocks.block() != BlockType.EMPTY_ID) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        @Override
        public int fullBlocksAbove(int most) {
            Spot head = head();
            OptionalDouble top = ground(head.x(), head.z());
            if (top.isEmpty()) {
                return 0;
            }
            var blocks = new SectionReader(store.getExternalData().getWorld().getChunkStore()).sectionCursor();
            int found = 0;
            for (int y = MathUtil.floor(head.y()) + 1; y <= top.getAsDouble() && found < most; y++) {
                blocks.moveTo(MathUtil.floor(head.x()), y, MathUtil.floor(head.z()));
                if (full(blocks.block())) {
                    found++;
                }
            }
            return found;
        }

        /** Glass, slabs, stairs, doors and plants are not full blocks. */
        private static boolean full(int block) {
            BlockType type = block == 0 ? null : BlockType.getAssetMap().getAsset(block);
            return type != null
                    && (type.getDrawType() == DrawType.Cube || type.getDrawType() == DrawType.CubeWithModel)
                    && type.getMaterial() == BlockMaterial.Solid
                    && type.getOpacity() == Opacity.Solid;
        }

        private static boolean stopsLight(int block) {
            BlockType type = block == 0 ? null : BlockType.getAssetMap().getAsset(block);
            return type != null && type.getOpacity() == Opacity.Solid;
        }

        @Override
        public void hurt(Danger danger, double share) {
            harm(danger.texts().death().orElse(danger.title()), share);
        }

        private void harm(String death, double share) {
            DamageCause cause = DamageCause.getAssetMap().getAsset(UNARMOURED);
            var health = stats.get(DefaultEntityStatTypes.getHealth());
            if (cause == null || health == null) {
                return;
            }
            var source = new Damage.EnvironmentSource(death);
            DamageSystems.executeDamage(entity, commands, new Damage(source, cause, (float) (health.getMax() * share)));
        }

        @Override
        public java.util.OptionalLong lastTeleport() {
            // Hytale writes this for every Teleport component: commands, warps, portals, respawns, other mods.
            TeleportRecord record = commands.getComponent(entity, TeleportRecord.getComponentType());
            return record == null || record.getLastTeleport() == null
                    ? java.util.OptionalLong.empty()
                    : java.util.OptionalLong.of(record.getLastTeleport().timestampNanos());
        }

        @Override
        public boolean openSky() {
            Spot head = head();
            return ground(head.x(), head.z()).stream().anyMatch(top -> top <= MathUtil.floor(head.y()));
        }

        @Override
        public OptionalDouble ground(double x, double z) {
            var chunks = store.getExternalData().getWorld().getChunkStore();
            int blockX = MathUtil.floor(x);
            int blockZ = MathUtil.floor(z);
            // Only what is loaded: the section at the head's height tells the column.
            var section = new SectionReader(chunks).sectionAt(blockX, MathUtil.floor(head().y()), blockZ);
            if (section == null || !section.isValid()) {
                return OptionalDouble.empty();
            }
            ChunkSection chunk = chunks.getStore().getComponent(section, ChunkSection.getComponentType());
            if (chunk == null
                    || chunk.getChunkColumnReference() == null
                    || !chunk.getChunkColumnReference().isValid()) {
                return OptionalDouble.empty();
            }
            HeightmapColumn heights =
                    chunks.getStore().getComponent(chunk.getChunkColumnReference(), HeightmapColumn.getComponentType());
            return heights == null ? OptionalDouble.empty() : OptionalDouble.of(heights.getHeight(blockX, blockZ));
        }

        @Override
        public boolean show(Sign sign, Spot at) {
            var position = new Vector3d(at.x(), at.y(), at.z());
            switch (sign) {
                case MARK -> {
                    if (!shipped.all("Dungeon_Goblin_Hazard_Quadrant_Warning")) {
                        return false;
                    }
                    ParticleUtil.spawnParticleEffect("Dungeon_Goblin_Hazard_Quadrant_Warning", position, commands);
                }
                case METEOR -> {
                    // All three or nothing: a crash must have been seen coming, and be seen.
                    if (!shipped.all("Dungeon_Goblin_Hazard_Quadrant_Warning", "MT_Meteor_Streak", "Explosion_Big")) {
                        return false;
                    }
                    ParticleUtil.spawnParticleEffect("Dungeon_Goblin_Hazard_Quadrant_Warning", position, commands);
                    ParticleUtil.spawnParticleEffect("MT_Meteor_Streak", position, commands);
                }
                case STRIKE -> {
                    ParticleUtil.spawnParticleEffect("Lightning", position, commands);
                    sound("SFX_Global_Weather_Thunder", position);
                }
                case WHIRL -> {
                    if (!shipped.all("MT_Tornado")) {
                        return false;
                    }
                    ParticleUtil.spawnParticleEffect("MT_Tornado", position, commands);
                }
                case CRASH -> {
                    ParticleUtil.spawnParticleEffect("Explosion_Big", position, commands);
                    sound("SFX_Explosion_Boomshroom", position);
                }
            }
            return true;
        }

        private void sound(String name, Vector3d position) {
            int sound = SoundEvent.getAssetMap().getIndex(name);
            if (sound != Integer.MIN_VALUE) {
                SoundUtil.playSoundEvent3d(sound, SoundCategory.SFX, position.x, position.y, position.z, commands);
            }
        }

        @Override
        public void strike(String death, double share) {
            harm(death, share);
        }

        @Override
        public boolean frozen() {
            return effects.hasEffect(EntityEffect.getAssetMap().getIndex(FROSTBITE));
        }

        @Override
        public void slow() {
            effect("MT_Tornado_Slow", true);
        }

        @Override
        public void die() {
            DamageCause cause = DamageCause.getAssetMap().getAsset(UNARMOURED);
            var health = stats.get(DefaultEntityStatTypes.getHealth());
            if (cause == null || health == null) {
                return;
            }
            // As Hytale's own /kill does, so nothing that lowers damage can keep the player floating.
            var source = new Damage.EnvironmentSource("multiversaltale.death.gave_up");
            DeathComponent.tryAddComponent(commands, entity, new Damage(source, cause, health.getMax()));
        }

        @Override
        public void addBreath(double share) {
            var oxygen = stats.get(DefaultEntityStatTypes.getOxygen());
            if (oxygen != null) {
                stats.addStatValue(DefaultEntityStatTypes.getOxygen(), (float) (oxygen.getMax() * share));
            }
        }

        @Override
        public Optional<Suit> suit() {
            return WornSuit.of(entity, store, suits).map(WornSuit::suit);
        }

        @Override
        public void keepGas(double seconds) {
            WornSuit.of(entity, store, suits).ifPresent(worn -> worn.keepGas(seconds));
        }

        @Override
        public void askBreathAgain() {
            HytaleBreathing.forget(store.getComponent(entity, BreathingComponent.getComponentType()));
        }

        @Override
        public void suffer(Set<Affliction> now) {
            effect(PASSED_OUT, now.contains(Affliction.PASSED_OUT));
            effect(FROSTBITE, now.contains(Affliction.SLOWED));
            effect(HEAT_BURN, now.contains(Affliction.BURNING));
            int health = DefaultEntityStatTypes.getHealth();
            if (now.contains(Affliction.NOT_HEALING)) {
                notHealing.add(player);
                stats.setStatChangeSuppressed(health, StatChangeDirection.RAISE, true);
            } else if (notHealing.remove(player)) {
                stats.setStatChangeSuppressed(health, StatChangeDirection.RAISE, false);
            }
        }

        private void effect(String id, boolean wanted) {
            int index = EntityEffect.getAssetMap().getIndex(id);
            EntityEffect effect = EntityEffect.getAssetMap().getAsset(id);
            if (effect == null) {
                return;
            }
            if (wanted) {
                // Starts its few seconds again, so it ends alone if our turns ever stop.
                effects.addEffect(entity, effect, effect.getDuration(), OverlapBehavior.OVERWRITE, commands);
            } else if (effects.hasEffect(index)) {
                effects.removeEffect(entity, index, commands);
            }
        }
    }
}
