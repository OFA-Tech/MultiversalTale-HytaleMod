package net.ofatech.multiversaltale.application.place;

import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Teleport requests between players, which another mod runs and asks us about. */
@FunctionalInterface
public interface TeleportRequests {

    /** The subscription must be closed with the mod, or the rule goes on being asked. */
    Subscription guard(Rule rule);

    /** Asked on a world's thread or the shared timer: it must answer at once. */
    interface Rule {
        /** {@code other} is the one who stands at the destination. */
        boolean mayTravel(PlayerId traveller, PlayerId other, String fromWorld, String toWorld);
    }
}
