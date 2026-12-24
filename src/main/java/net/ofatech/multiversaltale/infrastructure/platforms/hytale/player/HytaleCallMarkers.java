package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.events.AddWorldEvent;
import com.hypixel.hytale.server.core.universe.world.worldmap.WorldMapManager.MarkerProvider;
import com.hypixel.hytale.server.core.universe.world.worldmap.markers.MapMarkerBuilder;
import java.util.List;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.space.EmergencyCall;
import net.ofatech.multiversaltale.domain.ports.game.CallMarkers;

/** Not seen in game. */
public final class HytaleCallMarkers implements CallMarkers {

    private final EventRegistry events;

    public HytaleCallMarkers(EventRegistry events) {
        this.events = events;
    }

    @Override
    public void show(Function<PlayerId, List<EmergencyCall>> calls) {
        MarkerProvider provider = (world, viewer, markers) -> {
            var self = viewer.getReference();
            List<EmergencyCall> visible = world.getPlayerRefs().stream()
                    .filter(player -> self != null && self.equals(player.getReference()))
                    .findFirst()
                    .map(player -> calls.apply(PlayerId.of(player.getUuid())))
                    .orElse(List.of());
            for (EmergencyCall call : visible) {
                if (!call.at().world().equals(world.getName())) {
                    continue;
                }
                PlayerRef caller = Universe.get().getPlayer(call.caller().value());
                if (caller == null) {
                    continue;
                }
                var at = new Transform(call.at().x(), call.at().y(), call.at().z());
                markers.addIgnoreViewDistance(new MapMarkerBuilder("MT_Call-" + caller.getUuid(), "Player.png", at)
                        .withCustomName("SOS " + caller.getUsername())
                        .build());
            }
        };
        events.registerGlobal(
                AddWorldEvent.class,
                (AddWorldEvent event) ->
                        event.getWorld().getWorldMapManager().addMarkerProvider("multiversaltale_calls", provider));
    }
}
