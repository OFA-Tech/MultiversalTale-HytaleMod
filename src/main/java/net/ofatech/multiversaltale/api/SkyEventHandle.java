package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.result.Result;

/** An event a mod added. {@link #close} takes it out again and ends it where it runs. */
public interface SkyEventHandle extends Subscription {

    /**
     * Starts your event in a world, without a player or a permission. Refused while the admins have sky events or this event
     * switched off, if the world is not one of the event's places, and if another mod's event of this id is the one in use.
     * Starting one that was already started changes nothing.
     */
    Result<Void> start(String world);

    /** Ends your event in a world. */
    Result<Void> stop(String world);
}
