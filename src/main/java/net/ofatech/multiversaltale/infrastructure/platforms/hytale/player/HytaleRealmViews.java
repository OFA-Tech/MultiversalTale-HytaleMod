package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityVisibilityFilter;
import com.hypixel.hytale.server.core.modules.serverplayerlist.ServerPlayerListModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.UnlistedPlayers;
import net.ofatech.multiversaltale.domain.ports.game.RealmViews;

/**
 * Our own filter and our own list packets: Hytale's hidden-players list is shared with other mods, who could not tell
 * ours from theirs. Not seen in game.
 */
public final class HytaleRealmViews implements RealmViews {

    private final HytaleOpenSpaceMarkers map;
    private volatile Sight sight = (viewer, viewerWorld, other, otherWorld) -> true;
    private final UnlistedPlayers list = new UnlistedPlayers(
            (viewer, other) -> {
                PlayerRef ref = Universe.get().getPlayer(viewer.value());
                if (ref != null) {
                    ServerPlayerListModule.get().onPlayerHiddenForViewer(ref, other.value());
                }
            },
            (viewer, other) -> {
                PlayerRef ref = Universe.get().getPlayer(viewer.value());
                // Somebody another mod or /hide keeps hidden stays off the list.
                if (ref != null && !ref.getHiddenPlayersManager().isPlayerHidden(other.value())) {
                    ServerPlayerListModule.get().onPlayerShownForViewer(ref, other.value());
                }
            });

    public HytaleRealmViews(
            ComponentRegistryProxy<EntityStore> registry, EventRegistry events, HytaleOpenSpaceMarkers map) {
        this.map = map;
        registry.registerSystem(new Apart());
        events.registerGlobal(
                PlayerDisconnectEvent.class,
                (PlayerDisconnectEvent event) ->
                        list.forget(PlayerId.of(event.getPlayerRef().getUuid())));
    }

    @Override
    public void separate(Sight question) {
        sight = question;
        map.separate(question);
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
        sight = (viewer, viewerWorld, other, otherWorld) -> true;
        map.separate(sight);
        map.clear();
        list.showAll();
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
}
