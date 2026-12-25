package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.function.ToDoubleFunction;
import net.ofatech.technicalcore.api.TechnicalCoreApi;

/** The only class that names TechnicalCore, so nothing of it loads while it is not there. */
final class TechnicalCoreCalls {

    private TechnicalCoreCalls() {}

    /** @return takes the entry out again */
    static Runnable sunStrength(ToDoubleFunction<String> strength) {
        var entry = TechnicalCoreApi.find()
                .orElseThrow()
                .sunStrengths()
                .add("multiversaltale", "multiversaltale:places", 0, () -> strength::applyAsDouble);
        return entry::close;
    }
}
