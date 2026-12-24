package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.PlacesDisplay;
import net.ofatech.multiversaltale.domain.ports.game.PlacesScreen;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Not seen in game. */
public final class HytalePlacesDisplay implements PlacesDisplay {

    private final Log log;

    public HytalePlacesDisplay(Log log) {
        this.log = log;
    }

    @Override
    public void open(PlayerId player, PlacesScreen screen) {
        PlayerRef found = Universe.get().getPlayer(player.value());
        var entity = found == null ? null : found.getReference();
        if (entity == null) {
            screen.closed();
            return;
        }
        var store = entity.getStore();
        store.getExternalData().getWorld().execute(() -> {
            // The page would take the place of the respawn screen.
            if (!entity.isValid() || store.getComponent(entity, DeathComponent.getComponentType()) != null) {
                screen.closed();
                return;
            }
            try {
                store.getComponent(entity, Player.getComponentType())
                        .getPageManager()
                        .openCustomPage(entity, store, new PlacesPage(found, screen));
            } catch (RuntimeException e) {
                screen.closed();
                log.error("The Places page could not open", e);
            }
        });
    }
}
