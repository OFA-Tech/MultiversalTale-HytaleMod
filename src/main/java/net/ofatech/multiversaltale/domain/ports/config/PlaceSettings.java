package net.ofatech.multiversaltale.domain.ports.config;

import net.ofatech.multiversaltale.domain.event.Subscription;

/** What the server's admins decide about places. */
public interface PlaceSettings {

    /** Whether players choke where there is no air. */
    boolean airDanger();

    Subscription onAirDangerChange(Runnable listener);
}
