package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.SessionsApi;
import net.ofatech.multiversaltale.domain.ports.game.Combat;

final class ControlCoreCombat {

    private ControlCoreCombat() {}

    static Combat connect() {
        return of(ControlCoreApi.get().sessions());
    }

    static Combat of(SessionsApi sessions) {
        return player -> sessions.inCombat(net.ofatech.controlcore.domain.model.PlayerId.of(player.value()));
    }
}
