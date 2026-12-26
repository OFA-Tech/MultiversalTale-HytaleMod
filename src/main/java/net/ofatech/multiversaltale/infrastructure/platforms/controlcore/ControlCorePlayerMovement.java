package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.PlayerMovementApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;
import net.ofatech.multiversaltale.domain.ports.system.Log;

final class ControlCorePlayerMovement implements PlayerMovement {

    private static final String MOD = "OFATech:MultiversalTale";

    private final PlayerMovementApi movement;
    private final Log log;
    private volatile boolean warned;

    private ControlCorePlayerMovement(PlayerMovementApi movement, Log log) {
        this.movement = movement;
        this.log = log;
    }

    static PlayerMovement connect(Log log) {
        return new ControlCorePlayerMovement(ControlCoreApi.get().playerMovement(), log);
    }

    @Override
    public boolean frozen(PlayerId player) {
        return movement.effective(
                        net.ofatech.controlcore.domain.model.PlayerId.of(player.value()), PlayerMovementApi.Stat.SPEED)
                .frozen();
    }

    @Override
    public void jump(PlayerId player, double factor) {
        var id = net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
        if (factor == 1) {
            movement.remove(MOD, "gravity", id, PlayerMovementApi.Stat.JUMP);
            return;
        }
        var set = movement.set(MOD, "gravity", id, PlayerMovementApi.Stat.JUMP, factor);
        if (!set.isSuccess() && !warned) {
            warned = true;
            log.warn("ControlCore refused the jump of a place, so players jump as usual there: " + set);
        }
    }
}
