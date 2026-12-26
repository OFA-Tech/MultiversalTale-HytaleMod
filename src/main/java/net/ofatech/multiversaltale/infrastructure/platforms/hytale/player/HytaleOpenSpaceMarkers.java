package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.modules.entity.component.Spectating;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.events.AddWorldEvent;
import com.hypixel.hytale.server.core.universe.world.worldmap.WorldMapManager.MarkerProvider;
import com.hypixel.hytale.server.core.universe.world.worldmap.markers.MapMarkerBuilder;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.OpenSpaceMarkers;

/** Not seen in game. */
public final class HytaleOpenSpaceMarkers implements OpenSpaceMarkers {

    private final EventRegistry events;
    private volatile BiFunction<Spot, Map<PlayerId, Spot>, Map<PlayerId, Spot>> elsewhere =
            (viewer, others) -> Map.of();

    private boolean registered;

    public HytaleOpenSpaceMarkers(EventRegistry events) {
        this.events = events;
    }

    @Override
    public void show(BiFunction<Spot, Map<PlayerId, Spot>, Map<PlayerId, Spot>> found) {
        elsewhere = found;
        if (registered) {
            return;
        }
        registered = true;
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
            Map<PlayerId, Spot> marked = elsewhere.apply(
                    spot(world, viewer),
                    others.entrySet().stream()
                            .collect(Collectors.toMap(Map.Entry::getKey, other -> spot(world, other.getValue()))));
            UUID here = world.getWorldConfig().getUuid();
            var hidden = marked.keySet().stream().map(PlayerId::value).collect(Collectors.toSet());
            // shortcut: Hytale has one filter per player and none of ours can be added to another mod's.
            // The world check lets the filter go quiet once the viewer has left.
            viewer.getWorldMapTracker()
                    .setPlayerMapFilter(other -> here.equals(other.getWorldUuid()) && hidden.contains(other.getUuid()));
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
