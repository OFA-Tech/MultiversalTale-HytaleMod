package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Optional;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.TeleportGuard;
import net.ofatech.controlcore.api.TeleportRequestsApi;
import net.ofatech.controlcore.domain.model.block.BlockSpot;
import net.ofatech.multiversaltale.application.place.TeleportRequests;
import net.ofatech.multiversaltale.domain.model.PlayerId;

final class ControlCoreTeleportRequests {

    private ControlCoreTeleportRequests() {}

    static TeleportRequests connect() {
        return over(ControlCoreApi.get().teleportRequests());
    }

    static TeleportRequests over(TeleportRequestsApi api) {
        return rule -> api.guard("multiversaltale", new Guard(rule))::close;
    }

    private record Guard(TeleportRequests.Rule rule) implements TeleportGuard {

        @Override
        public boolean mayTravel(
                net.ofatech.controlcore.domain.model.PlayerId traveller,
                net.ofatech.controlcore.domain.model.PlayerId other,
                BlockSpot from,
                BlockSpot to) {
            return rule.mayTravel(PlayerId.of(traveller.value()), PlayerId.of(other.value()), from.world(), to.world());
        }

        @Override
        public Optional<String> reasonFor(net.ofatech.controlcore.domain.model.PlayerId traveller, BlockSpot from) {
            return rule.reasonFor(PlayerId.of(traveller.value()), from.world());
        }
    }
}
