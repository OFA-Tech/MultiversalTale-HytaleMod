package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.multiversaltale.domain.ports.game.Claims;

final class ControlCoreClaims {

    private ControlCoreClaims() {}

    static Claims connect() {
        ClaimsApi claims = ControlCoreApi.get().claims();
        return (player, spot) -> claims.mayUse(
                net.ofatech.controlcore.domain.model.PlayerId.of(player.value()),
                spot.world(),
                (int) Math.floor(spot.x()),
                (int) Math.floor(spot.z()));
    }
}
