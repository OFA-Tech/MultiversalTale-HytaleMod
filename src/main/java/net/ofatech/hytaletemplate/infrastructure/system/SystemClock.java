package net.ofatech.hytaletemplate.infrastructure.system;

import java.time.Instant;
import net.ofatech.hytaletemplate.domain.ports.system.Clock;

public final class SystemClock implements Clock {

    @Override
    public Instant now() {
        return Instant.now();
    }
}
