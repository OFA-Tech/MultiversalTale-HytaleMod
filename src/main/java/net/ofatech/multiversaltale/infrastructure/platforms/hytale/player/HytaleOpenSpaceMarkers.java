package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.modules.entity.component.Spectating;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.events.AddWorldEvent;
import com.hypixel.hytale.server.core.universe.world.worldmap.WorldMapManager.MarkerProvider;
import com.hypixel.hytale.server.core.universe.world.worldmap.markers.MapMarkerBuilder;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.OpenSpaceMarkers;
import net.ofatech.multiversaltale.domain.ports.game.RealmViews;

/** Not seen in game. */
public final class HytaleOpenSpaceMarkers implements OpenSpaceMarkers {

    private final EventRegistry events;
    private volatile BiFunction<Spot, Map<PlayerId, Spot>, Map<PlayerId, Spot>> elsewhere =
            (viewer, others) -> Map.of();

    private boolean registered;
    private volatile RealmViews.Perception sight = (channel, actor, actorWorld, target, targetWorld) -> true;

    /** Viewers whose map filter is ours now; anybody else's is left alone. */
    private final Set<UUID> filtered = ConcurrentHashMap.newKeySet();

    public HytaleOpenSpaceMarkers(EventRegistry events) {
        this.events = events;
    }

    @Override
    public void show(BiFunction<Spot, Map<PlayerId, Spot>, Map<PlayerId, Spot>> found) {
        elsewhere = found;
        register();
    }

    /** Realms leave players off the map through here: a player has only one filter. */
    void separate(RealmViews.Perception question) {
        sight = question;
        register();
    }

    /** Takes our filter off everybody now; the next run of the map sets what is still needed. */
    void clear() {
        for (PlayerRef viewer : Universe.get().getPlayers()) {
            if (filtered.remove(viewer.getUuid())) {
                viewer.getWorldMapTracker().setPlayerMapFilter(null);
            }
        }
    }

    private synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // A player who comes back has a new map tracker, so the filter on it is not ours.
        events.registerGlobal(
                PlayerDisconnectEvent.class,
                (PlayerDisconnectEvent event) ->
                        filtered.remove(event.getPlayerRef().getUuid()));
        MarkerProvider provider = (world, player, markers) -> {
            var self = player.getReference();
            PlayerRef viewer = world.getPlayerRefs().stream()
                    .filter(ref -> self != null && self.equals(ref.getReference()))
                    .findFirst()
                    .orElse(null);
            if (viewer == null || !world.getGameplayConfig().getWorldMapConfig().isDisplayPlayers()) {
                return;
            }
            // Those Hytale's own player markers leave out stay left out of ours.
            boolean spectating = viewer.getComponentConcurrent(Spectating.getComponentType()) != null;
            Map<PlayerId, PlayerRef> others = world.getPlayerRefs().stream()
                    .filter(other -> !other.getUuid().equals(viewer.getUuid()))
                    .filter(other -> !viewer.getHiddenPlayersManager().isPlayerHidden(other.getUuid()))
                    .filter(other -> spectating || other.getComponentConcurrent(Spectating.getComponentType()) == null)
                    .collect(Collectors.toMap(other -> PlayerId.of(other.getUuid()), other -> other, (a, b) -> a));
            PlayerId me = PlayerId.of(viewer.getUuid());
            Set<PlayerId> unseen = others.keySet().stream()
                    .filter(other -> !sight.sees(me, world.getName(), other, world.getName()))
                    .collect(Collectors.toSet());
            unseen.forEach(others::remove);
            Map<PlayerId, Spot> marked = elsewhere.apply(
                    spot(world, viewer),
                    others.entrySet().stream()
                            .collect(Collectors.toMap(Map.Entry::getKey, other -> spot(world, other.getValue()))));
            UUID here = world.getWorldConfig().getUuid();
            var hidden = Stream.concat(marked.keySet().stream(), unseen.stream())
                    .map(PlayerId::value)
                    .collect(Collectors.toSet());
            // shortcut: Hytale has one filter per player and none of ours can be added to another mod's.
            // The world check lets the filter go quiet once the viewer has left.
            if (!hidden.isEmpty()) {
                filtered.add(viewer.getUuid());
                viewer.getWorldMapTracker()
                        .setPlayerMapFilter(
                                other -> here.equals(other.getWorldUuid()) && hidden.contains(other.getUuid()));
            } else if (filtered.remove(viewer.getUuid())) {
                viewer.getWorldMapTracker().setPlayerMapFilter(null);
            }
            marked.forEach((id, at) -> markers.addIgnoreViewDistance(
                    new MapMarkerBuilder("MT_Space-" + id.value(), "Player.png", new Transform(at.x(), at.y(), at.z()))
                            .withCustomName(others.get(id).getUsername())
                            .build()));
        };
        HytaleCallMarkers.onEveryWorld(
                add -> events.registerGlobal(
                        AddWorldEvent.class, (AddWorldEvent event) -> add.accept(event.getWorld())),
                () -> Universe.get().getWorlds().values(),
                (World world) -> world.getWorldMapManager().addMarkerProvider("multiversaltale_space", provider));
    }

    private static Spot spot(World world, PlayerRef player) {
        var at = player.getTransform().getPosition();
        return new Spot(world.getName(), at.x(), at.y(), at.z());
    }
}
