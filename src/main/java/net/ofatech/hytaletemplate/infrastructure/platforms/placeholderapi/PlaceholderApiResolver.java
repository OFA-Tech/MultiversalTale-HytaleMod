package net.ofatech.hytaletemplate.infrastructure.platforms.placeholderapi;

import at.helpch.placeholderapi.PlaceholderAPI;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import net.ofatech.hytaletemplate.domain.model.PlayerId;
import net.ofatech.hytaletemplate.domain.ports.capability.Placeholders;

/** Inbound: PlaceholderAPI → our {@link Placeholders} capability. */
final class PlaceholderApiResolver implements Placeholders {

    @Override
    public String resolve(PlayerId player, String text) {
        PlayerRef ref = Universe.get().getPlayer(player.value());
        return ref == null ? text : PlaceholderAPI.setPlaceholders(ref, text);
    }
}
