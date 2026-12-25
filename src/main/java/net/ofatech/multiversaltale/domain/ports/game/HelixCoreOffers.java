package net.ofatech.multiversaltale.domain.ports.game;

import java.util.UUID;
import net.ofatech.multiversaltale.domain.event.Subscription;

/** What we tell other mods out of HelixCore, when it is there, and what we ask it. */
public interface HelixCoreOffers {

    /** Closing takes it back. */
    Subscription start();

    /** Whether a player, or a group of players, answers for the creature with this entity id. */
    boolean answeredFor(UUID body);
}
