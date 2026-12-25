package net.ofatech.multiversaltale.domain.ports.place;

import java.time.Instant;

/** How often a crash may leave ore, counted for the whole server across restarts. */
public interface OreBudget {

    /** Counts one crash with ore, if one is left; false if not, or if it cannot be saved. */
    boolean take(Instant now);
}
