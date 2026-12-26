package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.multiversaltale.domain.ports.place.TimeKeeper;

/** ControlCore knows this from API 2.14.0 on; an older one has no /time of its own to hold back. */
final class ControlCoreTimeKeeper {

    private ControlCoreTimeKeeper() {}

    static TimeKeeper connect() {
        return over(ControlCoreApi.get());
    }

    static TimeKeeper over(ControlCoreApi api) {
        return world -> {
            try {
                return api.world().keepsTime("multiversaltale", world)::close;
            } catch (LinkageError e) {
                return () -> {};
            }
        };
    }
}
