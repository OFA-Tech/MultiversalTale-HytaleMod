package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.mapping.Messages;

public final class HytaleMessenger implements Messenger {

    @Override
    public void send(PlayerId player, String text) {
        PlayerRef ref = Universe.get().getPlayer(player.value());
        if (ref != null) {
            ref.sendMessage(Messages.text(text));
        }
    }

    @Override
    public void broadcast(String text) {
        Universe.get().sendMessage(Messages.text(text));
    }
}
