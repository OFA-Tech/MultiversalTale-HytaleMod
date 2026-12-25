package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.event.events.ecs.BreathingCheckEvent;
import com.hypixel.hytale.server.core.modules.entity.component.BreathingComponent;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.function.Predicate;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.danger.SuitKinds;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.Breathing;

public final class HytaleBreathing implements Breathing {

    private final ComponentRegistryProxy<EntityStore> registry;
    private final SuitKinds suits;

    public HytaleBreathing(ComponentRegistryProxy<EntityStore> registry, SuitKinds suits) {
        this.registry = registry;
        this.suits = suits;
    }

    @Override
    public void stopWhere(Predicate<Breather> noAir) {
        registry.registerSystem(new Check(noAir, suits));
        registry.registerSystem(new Arrival());
    }

    @Override
    public void askAgain() {
        for (World world : Universe.get().getWorlds().values()) {
            if (world.isAlive()) {
                world.execute(() -> world.getPlayerRefs().forEach(HytaleBreathing::askAgain));
            }
        }
    }

    private static void askAgain(PlayerRef player) {
        Ref<EntityStore> entity = player.getReference();
        if (entity != null && entity.isValid()) {
            forget(entity.getStore().getComponent(entity, BreathingComponent.getComponentType()));
        }
    }

    /** Without a last answer, Hytale's own breathing system asks again on its next turn. */
    static void forget(BreathingComponent breathing) {
        if (breathing != null) {
            breathing.setLastFluidId(-1);
        }
    }

    private static final class Check extends EntityEventSystem<EntityStore, BreathingCheckEvent> {

        private final Predicate<Breather> noAir;

        private final SuitKinds suits;

        Check(Predicate<Breather> noAir, SuitKinds suits) {
            super(BreathingCheckEvent.class);
            this.noAir = noAir;
            this.suits = suits;
        }

        @Override
        public void handle(
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands,
                @Nonnull BreathingCheckEvent event) {
            // In a liquid the place's air is not what is breathed. HelixCore's water breathers are answered there.
            if (!event.canBreathe()
                    || event.getFluidId() != Fluid.EMPTY_ID
                    || chunk.getArchetype().contains(Invulnerable.getComponentType())) {
                return;
            }
            var position = chunk.getComponent(index, TransformComponent.getComponentType())
                    .getPosition();
            String world = store.getExternalData().getWorld().getName();
            Spot spot = new Spot(world, position.x(), position.y(), position.z());
            PlayerId player = PlayerId.of(
                    chunk.getComponent(index, PlayerRef.getComponentType()).getUuid());
            Suit suit = WornSuit.of(chunk.getReferenceTo(index), store, suits)
                    .map(WornSuit::suit)
                    .orElse(Suit.NONE);
            if (noAir.test(new Breather(player, spot, suit))) {
                event.setCanBreathe(false);
            }
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), TransformComponent.getComponentType());
        }
    }

    /** A player keeps their last answer when they change worlds, and the new world may have other air. */
    private static final class Arrival extends RefSystem<EntityStore> {

        @Override
        public void onEntityAdded(
                @Nonnull Ref<EntityStore> entity,
                @Nonnull AddReason reason,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            forget(store.getComponent(entity, BreathingComponent.getComponentType()));
        }

        @Override
        public void onEntityRemove(
                @Nonnull Ref<EntityStore> entity,
                @Nonnull RemoveReason reason,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {}

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), BreathingComponent.getComponentType());
        }
    }
}
