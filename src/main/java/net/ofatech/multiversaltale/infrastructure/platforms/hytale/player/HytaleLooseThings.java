package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.builtin.mounts.NPCMountComponent;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.ProjectileComponent;
import com.hypixel.hytale.server.core.modules.entity.DespawnComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.modules.projectile.component.Projectile;
import com.hypixel.hytale.server.core.modules.time.TimeResource;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.game.LooseThings;
import org.joml.Vector3d;

/** Items, shots and creatures as Hytale has them. Not seen in game. */
public final class HytaleLooseThings implements LooseThings {

    private final ComponentRegistryProxy<EntityStore> registry;

    public HytaleLooseThings(ComponentRegistryProxy<EntityStore> registry) {
        this.registry = registry;
    }

    @Override
    public void everyTick(Turn turn) {
        registry.registerSystem(new Ticking(turn));
    }

    private static final class Ticking extends TickingSystem<EntityStore> {

        private final Turn turn;

        Ticking(Turn turn) {
            this.turn = turn;
        }

        @Override
        public void tick(float seconds, int systemIndex, @Nonnull Store<EntityStore> store) {
            World world = store.getExternalData().getWorld();
            Consumer<Thing> each = turn.tick(world.getName());
            Query<EntityStore> query = Query.and(
                    TransformComponent.getComponentType(),
                    UUIDComponent.getComponentType(),
                    Query.or(
                            ItemComponent.getComponentType(),
                            Projectile.getComponentType(),
                            ProjectileComponent.getComponentType(),
                            NPCComponent.getComponentType()));
            store.forEachChunk(query, (chunk, commands) -> {
                for (int index = 0; index < chunk.size(); index++) {
                    // A ridden mount goes with its rider, who is moved as a player.
                    NPCMountComponent mount = chunk.getComponent(index, NPCMountComponent.getComponentType());
                    if (mount == null || mount.getOwnerPlayerRef() == null) {
                        each.accept(new Found(world, chunk, index, commands));
                    }
                }
            });
        }
    }

    private record Found(World world, ArchetypeChunk<EntityStore> chunk, int index, CommandBuffer<EntityStore> commands)
            implements Thing {

        private Ref<EntityStore> ref() {
            return chunk.getReferenceTo(index);
        }

        @Override
        public UUID id() {
            return chunk.getComponent(index, UUIDComponent.getComponentType()).getUuid();
        }

        @Override
        public Kind kind() {
            if (chunk.getComponent(index, ItemComponent.getComponentType()) != null) {
                return Kind.ITEM;
            }
            return chunk.getComponent(index, NPCComponent.getComponentType()) != null ? Kind.CREATURE : Kind.SHOT;
        }

        @Override
        public Spot at() {
            var feet = chunk.getComponent(index, TransformComponent.getComponentType())
                    .getPosition();
            return new Spot(world.getName(), feet.x(), feet.y(), feet.z());
        }

        @Override
        public Vec speed() {
            Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
            if (velocity == null) {
                return Vec.ZERO;
            }
            var speed = velocity.getVelocity();
            return new Vec(speed.x(), speed.y(), speed.z());
        }

        @Override
        public boolean loaded(Spot to) {
            return world.getChunkStore().getChunkReference(ChunkUtil.indexChunkFromBlock(to.x(), to.z())) != null;
        }

        @Override
        public void move(Spot to, double turn, Vec speed) {
            Rotation3f look = new Rotation3f(chunk.getComponent(index, TransformComponent.getComponentType())
                    .getRotation());
            look.setYaw(look.yaw() - (float) turn);
            commands.addComponent(
                    ref(),
                    Teleport.getComponentType(),
                    new Teleport(world, new Vector3d(to.x(), to.y(), to.z()), look).withoutVelocityReset());
            set(speed);
        }

        @Override
        public void hold(Spot at) {
            chunk.getComponent(index, TransformComponent.getComponentType())
                    .setPosition(new Vector3d(at.x(), at.y(), at.z()));
            set(Vec.ZERO);
        }

        @Override
        public void remove() {
            commands.removeEntity(ref(), RemoveReason.REMOVE);
        }

        @Override
        public void lastAtLeast(double seconds) {
            DespawnComponent timer = chunk.getComponent(index, DespawnComponent.getComponentType());
            if (timer == null || timer.getDespawn() == null) {
                return;
            }
            Instant wanted = world.getEntityStore()
                    .getStore()
                    .getResource(TimeResource.getResourceType())
                    .getNow()
                    .plusSeconds((long) Math.ceil(seconds));
            if (timer.getDespawn().isBefore(wanted)) {
                timer.setDespawn(wanted);
            }
        }

        private void set(Vec speed) {
            Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
            if (velocity != null) {
                velocity.set(speed.x(), speed.y(), speed.z());
            }
        }
    }
}
