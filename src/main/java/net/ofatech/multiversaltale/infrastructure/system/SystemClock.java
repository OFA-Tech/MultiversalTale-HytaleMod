package net.ofatech.multiversaltale.infrastructure.system;

import java.time.Instant;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

public final class SystemClock implements Clock {

    @Override
    public Instant now() {
        return Instant.now();
    }
}
