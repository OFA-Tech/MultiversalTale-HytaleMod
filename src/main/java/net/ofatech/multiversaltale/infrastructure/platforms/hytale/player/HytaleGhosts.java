package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.tick.DelayedEntitySystem;
import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.event.events.player.PlayerChatEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.modules.entity.component.PersistentGameModeType;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathSystems;
import com.hypixel.hytale.server.core.modules.entity.gamemode.GameModeTypes;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.interaction.event.InteractionChainStartEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import org.joml.Vector3d;

/** Ghosts on Hytale's spectator mode, with our own rules asset. */
public final class HytaleGhosts implements GhostBodies {

    static final String MODE = "MT_Ghost";

    private final ComponentRegistryProxy<EntityStore> registry;
    private final EventRegistry events;
    private final HytaleBodies bodies;
    private final Log log;
    private final Failures failures = new Failures();
    private final List<Consumer<Ghost>> turns = new CopyOnWriteArrayList<>();

    private volatile Consumer<PlayerId> lost = player -> {};

    /** Who is in the mode now; chat is filtered off the world threads. */
    private final Set<UUID> ghosts = ConcurrentHashMap.newKeySet();

    public HytaleGhosts(
            ComponentRegistryProxy<EntityStore> registry, EventRegistry events, HytaleBodies bodies, Log log) {
        this.registry = registry;
        this.events = events;
        this.bodies = bodies;
        this.log = log;
    }

    @Override
    public void onDeath(Predicate<Death> becomesGhost, Consumer<Death> entered, Consumer<Death> notedRealm) {
        registry.registerSystem(new Deaths(becomesGhost, entered, notedRealm));
        registry.registerSystem(new Hands());
        events.registerAsyncGlobal(
                PlayerChatEvent.class,
                chat -> chat.thenApply(event -> {
                    event.setTargets(
                            hearers(ghosts, event.getSender().getUuid(), event.getTargets(), PlayerRef::getUuid));
                    return event;
                }));
        events.registerGlobal(PlayerDisconnectEvent.class, event -> leave(event.getPlayerRef()));
    }

    /** A ghost's message goes to ghosts only; anyone else's goes where it was going. */
    static <T> List<T> hearers(Set<UUID> ghosts, UUID sender, List<T> targets, Function<T, UUID> id) {
        if (!ghosts.contains(sender)) {
            return targets;
        }
        return targets.stream()
                .filter(target -> ghosts.contains(id.apply(target)))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    @Override
    public void onLost(Consumer<PlayerId> listener) {
        lost = listener;
    }

    @Override
    public void everySecond(Consumer<Ghost> turn) {
        if (turns.isEmpty()) {
            registry.registerSystem(new Turns());
        }
        turns.add(turn);
    }

    @Override
    public void atJoin(Predicate<PlayerId> wasGhost) {
        events.registerGlobal(PlayerReadyEvent.class, event -> {
            Ref<EntityStore> ref = event.getPlayerRef();
            World world = ref.getStore().getExternalData().getWorld();
            world.execute(() -> {
                if (!ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                PlayerRef player = store.getComponent(ref, PlayerRef.getComponentType());
                if (player == null || !wasGhost.test(PlayerId.of(player.getUuid()))) {
                    return;
                }
                // A killed server saves them in the mode, and then there is nothing to enter.
                try {
                    GameModeTypes.enter(ref, store, MODE);
                } catch (Throwable e) {
                    failures.report(log, "ghost join", "A kept ghost could not be put back", e);
                }
                if (MODE.equals(GameModeTypes.getCurrentTypeId(ref, store))) {
                    ghosts.add(player.getUuid());
                } else {
                    lost.accept(PlayerId.of(player.getUuid()));
                }
            });
        });
    }

    @Override
    public CompletableFuture<Boolean> revive(PlayerId id, Runnable out) {
        PlayerRef player = Universe.get().getPlayer(id.value());
        Ref<EntityStore> ref = player == null ? null : player.getReference();
        if (ref == null || !ref.isValid()) {
            return CompletableFuture.completedFuture(false);
        }
        World world = ref.getStore().getExternalData().getWorld();
        return CompletableFuture.supplyAsync(() -> ref.isValid() && respawn(ref, out), world);
    }

    @Override
    public boolean online(PlayerId id) {
        PlayerRef player = Universe.get().getPlayer(id.value());
        Ref<EntityStore> ref = player == null ? null : player.getReference();
        return ref != null && ref.isValid();
    }

    @Override
    public void release() {
        Set.copyOf(ghosts).forEach(uuid -> {
            PlayerRef player = Universe.get().getPlayer(uuid);
            if (player != null) {
                leave(player);
            }
        });
    }

    /** Out of the mode before the player is saved, so no saved player needs our asset. */
    private void leave(PlayerRef player) {
        Ref<EntityStore> ref = player.getReference();
        if (!ghosts.remove(player.getUuid()) || ref == null || !ref.isValid()) {
            return;
        }
        World world = ref.getStore().getExternalData().getWorld();
        Runnable out = () -> {
            if (ref.isValid() && MODE.equals(GameModeTypes.getCurrentTypeId(ref, ref.getStore()))) {
                GameModeTypes.exit(ref, ref.getStore());
            }
        };
        if (world.isInThread()) {
            out.run();
        } else {
            world.execute(out);
        }
    }

    /** On the world's thread. */
    private boolean respawn(Ref<EntityStore> ref, Runnable out) {
        Store<EntityStore> store = ref.getStore();
        PlayerRef player = store.getComponent(ref, PlayerRef.getComponentType());
        if (player == null
                || !MODE.equals(GameModeTypes.getCurrentTypeId(ref, store))
                || !GameModeTypes.exit(ref, store)) {
            return false;
        }
        ghosts.remove(player.getUuid());
        out.run();
        World world = store.getExternalData().getWorld();
        bodies.clearLanding(player.getUuid());
        world.getDeathConfig()
                .getRespawnController()
                .respawnPlayer(world, ref, store)
                .whenCompleteAsync(
                        (done, failed) -> {
                            if (failed != null) {
                                failures.report(log, "respawn", "A ghost could not be respawned", failed);
                            }
                            // Whatever the respawn did, a ghost that ends must not be left without air.
                            bodies.revived(player.getUuid());
                        },
                        world);
        return true;
    }

    private static Spot spot(Store<EntityStore> store, Vector3d at) {
        return new Spot(store.getExternalData().getWorld().getName(), at.x(), at.y(), at.z());
    }

    private final class Deaths extends DeathSystems.OnDeathSystem {

        private final Predicate<Death> becomesGhost;

        private final Consumer<Death> entered;

        private final Consumer<Death> notedRealm;

        Deaths(Predicate<Death> becomesGhost, Consumer<Death> entered, Consumer<Death> notedRealm) {
            this.entered = entered;
            this.becomesGhost = becomesGhost;
            this.notedRealm = notedRealm;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), TransformComponent.getComponentType());
        }

        @Nonnull
        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.BEFORE, DeathSystems.PlayerDeathScreen.class));
        }

        @Override
        public void onComponentAdded(
                @Nonnull Ref<EntityStore> ref,
                @Nonnull DeathComponent death,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands) {
            try {
                PlayerRef player = store.getComponent(ref, PlayerRef.getComponentType());
                Vector3d at = store.getComponent(ref, TransformComponent.getComponentType())
                        .getPosition();
                // An arrow's source is its shooter, and so is a poison's while they are there.
                Ref<EntityStore> attacker = death.getDeathInfo() != null
                                && death.getDeathInfo().getSource() instanceof Damage.EntitySource source
                        ? source.getRef()
                        : null;
                boolean there = attacker != null && attacker.isValid() && attacker.getStore() == store;
                boolean byPlayer = there && store.getComponent(attacker, PlayerRef.getComponentType()) != null;
                UUIDComponent creature =
                        there && !byPlayer ? store.getComponent(attacker, UUIDComponent.getComponentType()) : null;
                UUID uuid = player.getUuid();
                Death found = new Death(
                        PlayerId.of(uuid), spot(store, at), byPlayer, creature == null ? null : creature.getUuid());
                if (!allowsGhost(
                        found,
                        store.getExternalData().getWorld().getGameModeTypeOnDeath() != null,
                        becomesGhost,
                        notedRealm)) {
                    ghosts.remove(uuid);
                    return;
                }
                // Before Hytale's own system, which would open the respawn screen.
                death.setShowDeathMenu(false);
                commands.run(later -> {
                    if (!ref.isValid()) {
                        return;
                    }
                    bodies.haunting(uuid, true);
                    try {
                        if (GameModeTypes.enterOnDeath(ref, later, MODE)) {
                            ghosts.add(uuid);
                            entered.accept(found);
                            return;
                        }
                    } finally {
                        bodies.haunting(uuid, false);
                    }
                    // Another mod refused the mode: an ordinary respawn, or they would lie there with no screen.
                    lost.accept(PlayerId.of(uuid));
                    DeathComponent.respawn(later, ref);
                });
            } catch (Throwable e) {
                failures.report(log, "ghost", "A death could not be turned into a ghost", e);
            }
        }
    }

    static boolean allowsGhost(
            Death death, boolean worldSetsMode, Predicate<Death> becomesGhost, Consumer<Death> noteRealm) {
        if (worldSetsMode) {
            noteRealm.accept(death);
            return false;
        }
        return becomesGhost.test(death);
    }

    /**
     * The look of a ghost, a few seconds at a time: Hytale saves effects with the player, so an endless one would
     * stay on them after a killed server and the mod's removal.
     */
    private static void look(Ref<EntityStore> ref, CommandBuffer<EntityStore> commands) {
        EffectControllerComponent effects = commands.getComponent(ref, EffectControllerComponent.getComponentType());
        EntityEffect effect = EntityEffect.getAssetMap().getAsset("Spectator");
        if (effects != null && effect != null) {
            effects.addEffect(ref, effect, 3, OverlapBehavior.OVERWRITE, commands);
        }
    }

    /**
     * Ghosts only watch. Cancelled here because the mode's own way of blocking interactions is saved with the
     * player and would stay after the mod is removed.
     */
    private static final class Hands extends EntityEventSystem<EntityStore, InteractionChainStartEvent> {

        Hands() {
            super(InteractionChainStartEvent.class);
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), PersistentGameModeType.getComponentType());
        }

        @Override
        public void handle(
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands,
                @Nonnull InteractionChainStartEvent event) {
            PersistentGameModeType mode = chunk.getComponent(index, PersistentGameModeType.getComponentType());
            if (MODE.equals(mode.getGameModeTypeId()) && event.getType() != InteractionType.GameModeSwap) {
                event.setCancelled(true);
            }
        }
    }

    private final class Turns extends DelayedEntitySystem<EntityStore> {

        Turns() {
            super(1);
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), TransformComponent.getComponentType());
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
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (!MODE.equals(GameModeTypes.getCurrentTypeId(ref, store))) {
                // Our own ways out forget them first, so something else took them out.
                if (ghosts.remove(player.getUuid())) {
                    lost.accept(PlayerId.of(player.getUuid()));
                }
                return;
            }
            look(ref, commands);
            TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
            ghosts.add(player.getUuid());
            Ghost ghost = new Ghost() {
                @Override
                public PlayerId player() {
                    return PlayerId.of(player.getUuid());
                }

                @Override
                public Spot at() {
                    return spot(store, transform.getPosition());
                }

                @Override
                public void moveTo(Spot to) {
                    commands.addComponent(
                            ref,
                            Teleport.getComponentType(),
                            Teleport.createForPlayer(new Vector3d(to.x(), to.y(), to.z()), transform.getRotation()));
                }

                @Override
                public void revive(Runnable out) {
                    commands.run(later -> {
                        if (ref.isValid()) {
                            respawn(ref, out);
                        }
                    });
                }
            };
            try {
                turns.forEach(turn -> turn.accept(ghost));
            } catch (Throwable e) {
                failures.report(log, "ghost turn", "A ghost's turn failed", e);
            }
        }
    }
}
