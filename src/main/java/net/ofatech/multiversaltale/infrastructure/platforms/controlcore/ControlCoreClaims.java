package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.Claims;

final class ControlCoreClaims {

    private ControlCoreClaims() {}

    static Claims connect() {
        return over(ControlCoreApi.get().claims());
    }

    static Claims over(ClaimsApi claims) {
        return new Claims() {
            @Override
            public boolean mayUse(PlayerId player, Spot spot) {
                return claims.problem().isEmpty() && claims.mayUse(id(player), spot.world(), x(spot), z(spot));
            }

            @Override
            public boolean mayUseWithoutTrust(PlayerId player, Spot spot) {
                return claims.problem().isEmpty()
                        && claims.mayUseWithoutTrust(id(player), spot.world(), x(spot), z(spot));
            }
        };
    }

    private static net.ofatech.controlcore.domain.model.PlayerId id(PlayerId player) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
    }

    private static int x(Spot spot) {
        return (int) Math.floor(spot.x());
    }

    private static int z(Spot spot) {
        return (int) Math.floor(spot.z());
    }
}
