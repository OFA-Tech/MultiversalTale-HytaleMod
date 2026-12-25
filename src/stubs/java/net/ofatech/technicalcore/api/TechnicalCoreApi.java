package net.ofatech.technicalcore.api;

import java.util.Optional;
import net.ofatech.technicalcore.domain.energy.SunStrength;

/** Only what we call; see StubCheck. */
public interface TechnicalCoreApi {

    static Optional<TechnicalCoreApi> find() {
        throw new UnsupportedOperationException("stub");
    }

    AddonList<SunStrength> sunStrengths();
}
