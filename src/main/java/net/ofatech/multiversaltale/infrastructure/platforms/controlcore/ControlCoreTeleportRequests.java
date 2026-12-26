package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.TeleportRequestsApi;
import net.ofatech.multiversaltale.application.place.TeleportRequests;
import net.ofatech.multiversaltale.domain.model.PlayerId;

final class ControlCoreTeleportRequests {

    private ControlCoreTeleportRequests() {}

    static TeleportRequests connect() {
        return over(ControlCoreApi.get().teleportRequests());
    }

    static TeleportRequests over(TeleportRequestsApi api) {
        return rule -> api.guard(
                "multiversaltale",
                (traveller, other, from, to) -> rule.mayTravel(
                        PlayerId.of(traveller.value()), PlayerId.of(other.value()), from.world(), to.world()))::close;
    }
}
