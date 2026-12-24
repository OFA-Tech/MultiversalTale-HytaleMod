package net.ofatech.multiversaltale.domain.ports.config;

import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;

/** What the server's admins decide about places. */
public interface PlaceSettings {

    /** How fast a danger acts; 1 is normal and 0 is switched off. */
    double speed(Danger danger);

    /** How far a call to everyone nearby goes, in blocks. */
    int callReach();

    /** Seconds between two emergency calls of one player. */
    int callWait();

    /** Minutes a player has to survive in space before they may go back for free. */
    int survivorWait();

    /** Whether players may travel to places and back while they are in a fight. */
    boolean travelInFights();

    /** @param listener told when any danger is switched or its speed changes */
    Subscription onDangerChange(Runnable listener);
}
