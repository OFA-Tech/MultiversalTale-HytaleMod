package net.ofatech.helixcore.domain.model.individual;

import java.util.UUID;

/** A record in HelixCore; we only read whom it belongs to. */
public final class Individual {

    public UUID owner() {
        throw new IllegalStateException("A stub: HelixCore is not here");
    }
}
