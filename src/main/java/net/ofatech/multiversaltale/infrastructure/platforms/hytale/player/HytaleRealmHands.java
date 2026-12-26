package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.builtin.adventure.farming.interactions.ChangeFarmingStageInteraction;
import com.hypixel.hytale.builtin.adventure.farming.interactions.FertilizeSoilInteraction;
import com.hypixel.hytale.builtin.adventure.farming.interactions.HarvestCropInteraction;
import com.hypixel.hytale.builtin.adventure.farming.interactions.UseWateringCanInteraction;
import com.hypixel.hytale.builtin.buildertools.interactions.PickupItemInteraction;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.RootDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EcsEvent;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.ICancellableEcsEvent;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.InteractionManager;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.InteractivelyPickupItemEvent;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent;
import com.hypixel.hytale.server.core.modules.interaction.event.InteractionChainStartEvent;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.RootInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.ChangeBlockInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.ChangeStateInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.CycleBlockGroupInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.PlaceFluidInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.data.ListCollector;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.CarryBlockInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.RefillContainerInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.SpawnPrefabInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.RealmViews;

/** Refuses whatever a barred player does to a block: every way ControlCore's claims know, and carrying one off. */
final class HytaleRealmHands {

    /** Hytale sends no block event before these change a block or take something up. */
    static final List<Class<? extends Interaction>> CHANGING = List.of(
            PlaceFluidInteraction.class,
            RefillContainerInteraction.class,
            ChangeBlockInteraction.class,
            CycleBlockGroupInteraction.class,
            HarvestCropInteraction.class,
            FertilizeSoilInteraction.class,
            UseWateringCanInteraction.class,
            ChangeFarmingStageInteraction.class,
            ChangeStateInteraction.class,
            CarryBlockInteraction.class,
            SpawnPrefabInteraction.class,
            PickupItemInteraction.class);

    // An interaction can lead back to itself, and the game's walk does not notice.
    private static final int DEEPEST = 200;

    private static final int MOST_STEPS = 20_000;

    private volatile RealmViews.Hands hands;

    HytaleRealmHands(ComponentRegistryProxy<EntityStore> registry) {
        registry.registerSystem(new Breaking());
        registry.registerSystem(new Damaging());
        registry.registerSystem(new Placing());
        registry.registerSystem(new Using());
        registry.registerSystem(new PickingUp());
        registry.registerSystem(new Starting());
    }

    void ask(RealmViews.Hands question) {
        hands = question;
    }

    boolean onlyWatches(PlayerId player, String world) {
        RealmViews.Hands now = hands;
        return now != null && now.onlyWatches(player, world);
    }

    void letGo() {
        hands = null;
    }

    private static boolean changes(RootInteraction root, InteractionType type, InteractionContext context) {
        Changes found = new Changes();
        try {
            InteractionManager.walkChain(found, type, context, root);
        } catch (EndlessChain e) {
            return true;
        }
        return found.getList().contains(true);
    }

    /** Cancels what a barred player does, if it {@code touches} a block or takes something up. */
    private <E extends EcsEvent & ICancellableEcsEvent> void refuse(
            int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store, E event, Predicate<E> touches) {
        RealmViews.Hands now = hands;
        PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
        if (now == null || player == null) {
            return;
        }
        PlayerId id = PlayerId.of(player.getUuid());
        // The chain is read only for someone barred: it is the dear part, and it starts on every swing.
        if (now.barred(id, store.getExternalData().getWorld().getName()) && touches.test(event)) {
            event.setCancelled(true);
            now.refused(id);
        }
    }

    private final class Breaking extends EntityEventSystem<EntityStore, BreakBlockEvent> {

        Breaking() {
            super(BreakBlockEvent.class);
        }

        /** First, so nothing else acts on a change that will not happen. */
        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return RootDependency.firstSet();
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
                @Nonnull BreakBlockEvent event) {
            refuse(index, chunk, store, event, any -> true);
        }
    }

    private final class Damaging extends EntityEventSystem<EntityStore, DamageBlockEvent> {

        Damaging() {
            super(DamageBlockEvent.class);
        }

        /** First, so nothing else acts on a change that will not happen. */
        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return RootDependency.firstSet();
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
                @Nonnull DamageBlockEvent event) {
            refuse(index, chunk, store, event, any -> true);
        }
    }

    private final class Placing extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

        Placing() {
            super(PlaceBlockEvent.class);
        }

        /** First, so nothing else acts on a change that will not happen. */
        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return RootDependency.firstSet();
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
                @Nonnull PlaceBlockEvent event) {
            refuse(index, chunk, store, event, any -> true);
        }
    }

    private final class Using extends EntityEventSystem<EntityStore, UseBlockEvent.Pre> {

        Using() {
            super(UseBlockEvent.Pre.class);
        }

        /** First, so nothing else acts on a change that will not happen. */
        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return RootDependency.firstSet();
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
                @Nonnull UseBlockEvent.Pre event) {
            refuse(index, chunk, store, event, any -> true);
        }
    }

    private final class PickingUp extends EntityEventSystem<EntityStore, InteractivelyPickupItemEvent> {

        PickingUp() {
            super(InteractivelyPickupItemEvent.class);
        }

        /** First, so nothing else acts on a change that will not happen. */
        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return RootDependency.firstSet();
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
                @Nonnull InteractivelyPickupItemEvent event) {
            refuse(index, chunk, store, event, any -> true);
        }
    }

    private final class Starting extends EntityEventSystem<EntityStore, InteractionChainStartEvent> {

        Starting() {
            super(InteractionChainStartEvent.class);
        }

        /** First, so nothing else acts on a change that will not happen. */
        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return RootDependency.firstSet();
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
                @Nonnull InteractionChainStartEvent event) {
            refuse(
                    index,
                    chunk,
                    store,
                    event,
                    started -> changes(
                            started.getChain().getInitialRootInteraction(), started.getType(), started.getContext()));
        }
    }

    private static final class Changes extends ListCollector<Boolean> {

        private int depth;
        private int steps;

        Changes() {
            super((tag, context, interaction) ->
                    CHANGING.stream().anyMatch(changing -> changing.isInstance(interaction)));
        }

        @Override
        public void into(InteractionContext context, Interaction interaction) {
            if (++depth > DEEPEST || ++steps > MOST_STEPS) {
                throw new EndlessChain();
            }
        }

        @Override
        public void outof() {
            depth--;
        }
    }

    private static final class EndlessChain extends RuntimeException {

        private static final long serialVersionUID = 1L;

        EndlessChain() {
            super(null, null, false, false);
        }
    }
}
