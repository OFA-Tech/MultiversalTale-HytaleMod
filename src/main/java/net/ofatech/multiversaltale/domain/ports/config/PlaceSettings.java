package net.ofatech.multiversaltale.domain.ports.config;

import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;

/** What the server's admins decide about places. */
public interface PlaceSettings {

    /** How fast a danger acts; 1 is normal and 0 is switched off. */
    double speed(Danger danger);

    /** @param listener told when any danger is switched or its speed changes */
    Subscription onDangerChange(Runnable listener);
}
