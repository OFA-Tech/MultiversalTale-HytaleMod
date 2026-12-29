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
import com.hypixel.hytale.component.dependency.SystemTypeDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefChangeSystem;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageSystems;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.gamemode.GameModeTypes;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerInput;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSystems;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.system.PlayerVelocityInstructionSystem;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.GravityLanding;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.FloatingBody;
import org.joml.Vector3d;

/**
 * Way 3 of test 9 in spikes/moon-tests/PLAN.md: the server sets the player's whole speed every tick. Not seen in game.
 * Another way only has to replace this class.
 */
public final class HytaleFloating implements Floating {

    /** Hytale's pull on players, in blocks/s2. */
    private static final double PULL = 32;

    private final ComponentRegistryProxy<EntityStore> registry;
    private final Map<Ref<EntityStore>, GravityLanding> landings = new ConcurrentHashMap<>();

    public HytaleFloating(ComponentRegistryProxy<EntityStore> registry) {
        this.registry = registry;
    }

    @Override
    public void everyTick(Turn turn) {
        HytaleSky sky = new HytaleSky(registry);
        registry.registerSystem(new Turns(turn, sky));
        registry.registerSystem(new FirstLanding());
        registry.registerSystem(new Landed());
        registry.registerSystem(new Left());
        registry.registerSystem(new Teleported());
    }

    /**
     * Sends the speed that keeps a player moving like this until the next tick. Without a config the player's game
     * takes it as their whole speed; with one it kept falling. In game it takes two steps in a server tick, pulling
     * between them, so a quarter of the tick's pull is made up for.
     */
    static void send(Velocity velocity, Vec speed, double seconds) {
        set(velocity, speed.plus(new Vec(0, PULL * seconds / 4, 0)));
    }

    /** Replaces the changes of this tick, which {@link FloatingBody#withHits} has already counted. */
    private static void set(Velocity velocity, Vec speed) {
        velocity.getInstructions().clear();
        velocity.addInstruction(new Vector3d(speed.x(), speed.y(), speed.z()), null, ChangeVelocityType.Set);
    }

    private final class FirstLanding extends DamageEventSystem {
        @Override
        public SystemGroup<EntityStore> getGroup() {
            return DamageModule.get().getFilterDamageGroup();
        }

        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }

        @Override
        public void handle(
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands,
                @Nonnull Damage damage) {
            GravityLanding landing = landings.get(chunk.getReferenceTo(index));
            if (landing != null
                    && damage.getDamageCauseIndex() == DamageCause.getAssetMap().getIndex("Fall")
                    && landing.filterFall()) {
                damage.setCancelled(true);
            }
        }
    }

    /** The fall-damage system reads this same queue before player input consumes it. */
    private final class Landed extends EntityTickingSystem<EntityStore> {
        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return PlayerInput.getComponentType();
        }

        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(
                    new SystemDependency<>(Order.AFTER, DamageSystems.FallDamagePlayers.class),
                    new SystemDependency<>(Order.BEFORE, PlayerSystems.ProcessPlayerInput.class));
        }

        @Override
        public void tick(
                float seconds,
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            var ref = chunk.getReferenceTo(index);
            if (landings.containsKey(ref)
                    && chunk.getComponent(index, PlayerInput.getComponentType()).getMovementUpdateQueue().stream()
                            .anyMatch(entry -> entry instanceof PlayerInput.SetMovementStates state
                                    && state.movementStates().onGround)) {
                landings.remove(ref);
            }
        }
    }

    private final class Left extends RefSystem<EntityStore> {
        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }

        @Override
        public void onEntityAdded(
                @Nonnull Ref<EntityStore> ref,
                @Nonnull AddReason reason,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {}

        @Override
        public void onEntityRemove(
                @Nonnull Ref<EntityStore> ref,
                @Nonnull RemoveReason reason,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            landings.remove(ref);
        }
    }

    private final class Teleported extends RefChangeSystem<EntityStore, Teleport> {
        @Nonnull
        @Override
        public ComponentType<EntityStore, Teleport> componentType() {
            return Teleport.getComponentType();
        }

        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }

        @Override
        public void onComponentAdded(
                @Nonnull Ref<EntityStore> ref,
                @Nonnull Teleport teleport,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            landings.remove(ref);
        }

        @Override
        public void onComponentRemoved(
                @Nonnull Ref<EntityStore> ref,
                @Nonnull Teleport teleport,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {}

        @Override
        public void onComponentSet(
                @Nonnull Ref<EntityStore> ref,
                @Nullable Teleport old,
                @Nonnull Teleport teleport,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            landings.remove(ref);
        }
    }

    private final class Turns extends EntityTickingSystem<EntityStore> {

        /** After hits have been added, and before Hytale sends them to the player. */
        private final Set<Dependency<EntityStore>> order = Set.of(
                new SystemTypeDependency<>(Order.AFTER, EntityModule.get().getVelocityModifyingSystemType()),
                new SystemDependency<>(Order.BEFORE, PlayerVelocityInstructionSystem.class));

        private final Turn turn;

        private final HytaleSky sky;

        Turns(Turn turn, HytaleSky sky) {
            this.sky = sky;
            this.turn = turn;
        }

        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return order;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(
                    PlayerRef.getComponentType(),
                    TransformComponent.getComponentType(),
                    Velocity.getComponentType(),
                    MovementManager.getComponentType(),
                    MovementStatesComponent.getComponentType());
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
            turn.take(new HytaleFloatingBody(seconds, index, chunk, store, commands, sky), seconds);
        }
    }

    private final class HytaleFloatingBody implements FloatingBody {

        private final double seconds;
        private final int index;
        private final ArchetypeChunk<EntityStore> chunk;
        private final Store<EntityStore> store;
        private final PlayerRef player;
        private final Velocity velocity;
        private final CommandBuffer<EntityStore> commands;
        private final HytaleSky sky;

        HytaleFloatingBody(
                double seconds,
                int index,
                ArchetypeChunk<EntityStore> chunk,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> commands,
                HytaleSky sky) {
            this.sky = sky;
            this.commands = commands;
            this.seconds = seconds;
            this.index = index;
            this.chunk = chunk;
            this.store = store;
            player = chunk.getComponent(index, PlayerRef.getComponentType());
            velocity = chunk.getComponent(index, Velocity.getComponentType());
        }

        @Override
        public PlayerId player() {
            return PlayerId.of(player.getUuid());
        }

        @Override
        public void show(List<OpenSpace.Seen> bodies, boolean blocky) {
            sky.show(player.getUuid(), chunk.getReferenceTo(index), chunk, index, store, commands, bodies, blocky);
        }

        @Override
        public Spot feet() {
            var position = chunk.getComponent(index, TransformComponent.getComponentType())
                    .getPosition();
            return new Spot(store.getExternalData().getWorld().getName(), position.x(), position.y(), position.z());
        }

        @Override
        public boolean canFloat() {
            var states = chunk.getComponent(index, MovementStatesComponent.getComponentType())
                    .getMovementStates();
            boolean held = states.onGround
                    || states.flying
                    || states.gliding
                    || states.climbing
                    || states.mantling
                    || states.inFluid
                    || states.mounting
                    || states.passenger
                    || states.sitting
                    || states.sleeping;
            return !held
                    && !chunk.getArchetype().contains(DeathComponent.getComponentType())
                    && !HytaleGhosts.MODE.equals(GameModeTypes.getCurrentTypeId(chunk.getReferenceTo(index), store));
        }

        @Override
        public boolean standing() {
            return chunk.getComponent(index, MovementStatesComponent.getComponentType())
                    .getMovementStates()
                    .onGround;
        }

        @Override
        public Vec ownSpeed() {
            var own = velocity.getClientVelocity();
            return new Vec(own.x(), own.y(), own.z());
        }

        @Override
        public Vec withHits(Vec speed) {
            Vec now = speed;
            for (var change : velocity.getInstructions()) {
                Vec hit = new Vec(
                        change.getVelocity().x(),
                        change.getVelocity().y(),
                        change.getVelocity().z());
                now = change.getType() == ChangeVelocityType.Set ? hit : now.plus(hit);
            }
            return now;
        }

        @Override
        public void move(Vec speed) {
            // Hytale resets these when a player enters a world, and other mods may too.
            if (movement().getSettings().airDragMin != 1) {
                air(1, 1, 0, 0, 0, 0, 0);
            }
            send(velocity, speed, seconds);
        }

        @Override
        public void moveTo(Spot spot) {
            set(velocity, Vec.ZERO);
            var rotation = chunk.getComponent(index, TransformComponent.getComponentType())
                    .getRotation();
            commands.addComponent(
                    chunk.getReferenceTo(index),
                    Teleport.getComponentType(),
                    Teleport.createForPlayer(
                            store.getExternalData().getWorld(), new Vector3d(spot.x(), spot.y(), spot.z()), rotation));
        }

        /** Not seen in game, nor which way the view's angle goes. */
        @Override
        public void carry(Spot spot, double turn) {
            Rotation3f look = new Rotation3f(chunk.getComponent(index, TransformComponent.getComponentType())
                    .getRotation());
            HeadRotation head = store.getComponent(chunk.getReferenceTo(index), HeadRotation.getComponentType());
            if (head != null) {
                look = new Rotation3f(head.getRotation());
            }
            look.setYaw(look.yaw() - (float) turn);
            var world = store.getExternalData().getWorld();
            var target = new Vector3d(spot.x(), spot.y(), spot.z());
            // Hytale brings the rider along with a teleported mount, but not the mount with a teleported rider.
            Player rider = store.getComponent(chunk.getReferenceTo(index), Player.getComponentType());
            var mount = rider == null || rider.getMountEntityId() == 0
                    ? null
                    : store.getExternalData().getRefFromNetworkId(rider.getMountEntityId());
            if (mount != null && mount.isValid()) {
                commands.addComponent(mount, Teleport.getComponentType(), new Teleport(world, target, look));
                return;
            }
            commands.addComponent(
                    chunk.getReferenceTo(index),
                    Teleport.getComponentType(),
                    Teleport.createForPlayer(world, target, look).withoutVelocityReset());
        }

        @Override
        public void brakeForWeight() {
            landings.computeIfAbsent(chunk.getReferenceTo(index), ref -> new GravityLanding())
                    .braked();
            velocity.setClient(0, 0, 0);
            stop();
        }

        @Override
        public void releaseWeight() {
            GravityLanding landing = landings.get(chunk.getReferenceTo(index));
            if (landing != null) {
                landing.released();
                if (standing() || chunk.getArchetype().contains(DeathComponent.getComponentType())) {
                    landings.remove(chunk.getReferenceTo(index));
                }
            }
        }

        @Override
        public void stop() {
            MovementSettings normal = movement().getDefaultSettings();
            air(
                    normal.airDragMin,
                    normal.airDragMax,
                    normal.airFrictionMin,
                    normal.airFrictionMax,
                    normal.airControlMinMultiplier,
                    normal.airControlMaxMultiplier,
                    normal.variableJumpFallForce);
            // The last push would otherwise never slow down.
            set(velocity, ownSpeed());
        }

        private MovementManager movement() {
            return chunk.getComponent(index, MovementManager.getComponentType());
        }

        /** Changes nothing else, because other mods change the rest. */
        private void air(
                float dragMin,
                float dragMax,
                float frictionMin,
                float frictionMax,
                float controlMin,
                float controlMax,
                float fallForce) {
            MovementSettings settings = movement().getSettings();
            settings.airDragMin = dragMin;
            settings.airDragMax = dragMax;
            settings.airFrictionMin = frictionMin;
            settings.airFrictionMax = frictionMax;
            settings.airControlMinMultiplier = controlMin;
            settings.airControlMaxMultiplier = controlMax;
            settings.variableJumpFallForce = fallForce;
            movement().update(player.getPacketHandler());
        }
    }
}
