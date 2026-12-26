package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.PlayerMovementApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;

final class ControlCorePlayerMovement implements PlayerMovement {

    private final PlayerMovementApi movement;

    private ControlCorePlayerMovement(PlayerMovementApi movement) {
        this.movement = movement;
    }

    static PlayerMovement connect() {
        return new ControlCorePlayerMovement(ControlCoreApi.get().playerMovement());
    }

    @Override
    public boolean frozen(PlayerId player) {
        return movement.effective(
                        net.ofatech.controlcore.domain.model.PlayerId.of(player.value()), PlayerMovementApi.Stat.SPEED)
                .frozen();
    }
}
