package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.server.core.permissions.PermissionsModule;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;

public final class HytalePermissions implements Permissions {

    @Override
    public boolean has(PlayerId player, String node) {
        return PermissionsModule.get().hasPermission(player.value(), node);
    }
}
