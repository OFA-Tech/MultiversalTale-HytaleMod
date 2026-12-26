package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.CanMove;
import net.ofatech.multiversaltale.domain.ports.game.OtherMovement;

/** Asks every mod that offers {@link CanMove}. */
final class ControlCoreOtherMovement {

    private ControlCoreOtherMovement() {}

    static OtherMovement connect() {
        return of(ControlCoreApi.get().links());
    }

    static OtherMovement of(LinksApi links) {
        return player ->
                links.askAll(CanMove.class, mod -> mod.canMove(player)).values().contains(true);
    }
}
