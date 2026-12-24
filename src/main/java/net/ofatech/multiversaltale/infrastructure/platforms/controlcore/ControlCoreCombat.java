package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.multiversaltale.domain.ports.game.Combat;

final class ControlCoreCombat {

    private ControlCoreCombat() {}

    static Combat connect() {
        var sessions = ControlCoreApi.get().sessions();
        return player -> sessions.inCombat(net.ofatech.controlcore.domain.model.PlayerId.of(player.value()));
    }
}
