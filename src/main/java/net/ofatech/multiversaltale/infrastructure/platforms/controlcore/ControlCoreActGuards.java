package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Optional;
import java.util.Set;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.PlayerAct;
import net.ofatech.controlcore.api.PlayerActsApi;
import net.ofatech.controlcore.api.PlayerGuard;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.ActGuards;
import net.ofatech.multiversaltale.domain.ports.game.Translations;

/** A held player is stopped from every act ControlCore knows. */
final class ControlCoreActGuards {

    private ControlCoreActGuards() {}

    static ActGuards connect(Translations translations) {
        return over(ControlCoreApi.get().playerActs(), translations);
    }

    static ActGuards over(PlayerActsApi api, Translations translations) {
        return (held, reason, wayOut) -> {
            PlayerGuard guard = new PlayerGuard() {
                @Override
                public Boolean mayAct(net.ofatech.controlcore.domain.model.PlayerId player, PlayerAct act) {
                    return !held.test(PlayerId.of(player.value()));
                }

                @Override
                public Optional<String> reason(net.ofatech.controlcore.domain.model.PlayerId player, PlayerAct act) {
                    return Optional.of(translations.text(PlayerId.of(player.value()), reason));
                }
            };
            return api.guard("multiversaltale", guard, Set.of(wayOut))::close;
        };
    }
}
