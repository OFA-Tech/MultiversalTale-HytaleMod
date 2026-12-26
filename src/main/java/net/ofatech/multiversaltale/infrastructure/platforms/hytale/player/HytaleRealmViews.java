package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.SystemGroup;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.event.EventPriority;
import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.registry.Registration;
import com.hypixel.hytale.server.core.entity.knockback.KnockbackComponent;
import com.hypixel.hytale.server.core.event.events.player.PlayerChatEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityVisibilityFilter;
import com.hypixel.hytale.server.core.modules.serverplayerlist.ServerPlayerListModule;
import com.hypixel.hytale.server.core.modules.voice.PlayerVoiceInterceptor;
import com.hypixel.hytale.server.core.modules.voice.VoiceModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.place.UnlistedPlayers;
import net.ofatech.multiversaltale.domain.ports.game.RealmViews;

/**
 * Our own filter and our own list packets: Hytale's hidden-players list is shared with other mods, who could not tell
 * ours from theirs. Not seen in game.
 */
public final class HytaleRealmViews implements RealmViews {

    private final HytaleOpenSpaceMarkers map;
    private final HytaleRealmHands hands;
    private final Optional<Registration> voice;
    private volatile Perception sight = (channel, actor, actorWorld, target, targetWorld) -> true;
    private final UnlistedPlayers list = new UnlistedPlayers(
            (viewer, other) -> {
                PlayerRef ref = Universe.get().getPlayer(viewer.value());
                ServerPlayerListModule players = ServerPlayerListModule.get();
                if (ref != null && players != null) {
                    players.onPlayerHiddenForViewer(ref, other.value());
                }
            },
            (viewer, other) -> {
                PlayerRef ref = Universe.get().getPlayer(viewer.value());
                // Somebody another mod or /hide keeps hidden stays off the list.
                ServerPlayerListModule players = ServerPlayerListModule.get();
                if (ref != null
                        && players != null
                        && !ref.getHiddenPlayersManager().isPlayerHidden(other.value())) {
                    players.onPlayerShownForViewer(ref, other.value());
                }
            });

    public HytaleRealmViews(
            ComponentRegistryProxy<EntityStore> registry, EventRegistry events, HytaleOpenSpaceMarkers map) {
        this.map = map;
        registry.registerSystem(new Apart());
        hands = new HytaleRealmHands(registry);
        registry.registerSystem(new Hitting());
        events.registerGlobal(
                PlayerDisconnectEvent.class,
                (PlayerDisconnectEvent event) ->
                        list.forget(PlayerId.of(event.getPlayerRef().getUuid())));
        // Last, so ControlCore still sees a message as sent to everyone and keeps it for reports.
        events.registerAsyncGlobal(
                EventPriority.LAST,
                PlayerChatEvent.class,
                chat -> chat.thenApply(event -> {
                    PlayerId speaker = PlayerId.of(event.getSender().getUuid());
                    String there = world(event.getSender().getWorldUuid());
                    event.setTargets(event.getTargets().stream()
                            .filter(target -> sight.hears(
                                    Realm.Channel.CHAT,
                                    PlayerId.of(target.getUuid()),
                                    world(target.getWorldUuid()),
                                    speaker,
                                    there))
                            .collect(Collectors.toCollection(ArrayList::new)));
                    return event;
                }));
        // shortcut: only voice by distance is kept apart. A mod that sends a voice to listeners it names, as a
        // radio does, is still heard by them; cancel those too if a realm has to silence radios.
        voice = keepVoiceApart(VoiceModule.get(), frame -> {
            PlayerId speaker = PlayerId.of(frame.speaker().getUuid());
            String there = world(frame.worldId());
            for (PlayerRef listener : Universe.get().getPlayers()) {
                if (!sight.hears(
                        Realm.Channel.VOICE,
                        PlayerId.of(listener.getUuid()),
                        world(listener.getWorldUuid()),
                        speaker,
                        there)) {
                    frame.excludeListener(listener.getUuid());
                }
            }
        });
    }

    /** Nothing where the server runs without the voice module: there is no voice to keep apart. */
    static Optional<Registration> keepVoiceApart(VoiceModule module, PlayerVoiceInterceptor apart) {
        return Optional.ofNullable(module).map(found -> found.addPlayerVoiceInterceptor(EventPriority.LAST, apart));
    }

    @Override
    public void separate(Perception question) {
        sight = question;
        map.separate(question);
    }

    @Override
    public void keepHandsOff(Hands question) {
        hands.ask(question);
    }

    @Override
    public void update(PlayerId viewer) {
        PlayerRef ref = Universe.get().getPlayer(viewer.value());
        if (ref != null) {
            update(ref, List.copyOf(Universe.get().getPlayers()));
        }
    }

    @Override
    public void update() {
        List<PlayerRef> players = List.copyOf(Universe.get().getPlayers());
        players.forEach(viewer -> update(viewer, players));
    }

    private void update(PlayerRef viewer, List<PlayerRef> players) {
        PlayerId me = PlayerId.of(viewer.getUuid());
        String here = world(viewer.getWorldUuid());
        list.update(
                me,
                players.stream()
                        .filter(other -> !other.getUuid().equals(viewer.getUuid()))
                        .map(other -> PlayerId.of(other.getUuid()))
                        .toList(),
                other -> {
                    PlayerRef ref = Universe.get().getPlayer(other.value());
                    return ref == null || sight.sees(me, here, other, world(ref.getWorldUuid()));
                });
    }

    private static String world(UUID id) {
        World world = id == null ? null : Universe.get().getWorld(id);
        return world == null ? null : world.getName();
    }

    @Override
    public void together() {
        sight = (channel, actor, actorWorld, target, targetWorld) -> true;
        map.separate(sight);
        map.clear();
        list.showAll();
        hands.letGo();
        voice.ifPresent(Registration::unregister);
    }

    /** Players the one looking may not see. Asked every tick, so they are seen again on the next one. */
    private final class Apart extends EntityVisibilityFilter {

        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }

        @Override
        public boolean appliesTo(
                @Nonnull ArchetypeChunk<EntityStore> chunk, int index, @Nonnull CommandBuffer<EntityStore> commands) {
            return chunk.getComponent(index, PlayerRef.getComponentType()) != null;
        }

        @Override
        public boolean isHidden(
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                int index,
                @Nonnull Ref<EntityStore> target,
                @Nonnull CommandBuffer<EntityStore> commands) {
            PlayerRef viewer = chunk.getComponent(index, PlayerRef.getComponentType());
            PlayerRef other = commands.getComponent(target, PlayerRef.getComponentType());
            if (viewer == null || other == null) {
                return false;
            }
            String here = commands.getExternalData().getWorld().getName();
            return !sight.sees(PlayerId.of(viewer.getUuid()), here, PlayerId.of(other.getUuid()), here);
        }
    }

    /** A player's hit on a player of another layer, and any hit of a watcher, does no damage and no knockback. */
    private final class Hitting extends DamageEventSystem {

        @Override
        public SystemGroup<EntityStore> getGroup() {
            return DamageModule.get().getFilterDamageGroup();
        }

        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return Query.any();
        }

        @Override
        public void handle(
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commands,
                @Nonnull Damage damage) {
            // A projectile's source is an entity source too, naming who shot it.
            if (!(damage.getSource() instanceof Damage.EntitySource source)
                    || !source.getRef().isValid()) {
                return;
            }
            PlayerRef attacker = store.getComponent(source.getRef(), PlayerRef.getComponentType());
            PlayerRef target = chunk.getComponent(index, PlayerRef.getComponentType());
            if (attacker == null) {
                return;
            }
            PlayerId from = PlayerId.of(attacker.getUuid());
            // A watcher's hit does nothing to anything; another layer's only matters between players.
            if (!hands.onlyWatches(from, world(attacker.getWorldUuid()))
                    && (target == null
                            || sight.perceives(
                                    Realm.Channel.HITTING,
                                    from,
                                    world(attacker.getWorldUuid()),
                                    PlayerId.of(target.getUuid()),
                                    world(target.getWorldUuid())))) {
                return;
            }
            damage.setCancelled(true);
            commands.tryRemoveComponent(chunk.getReferenceTo(index), KnockbackComponent.getComponentType());
        }
    }
}
