package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.event.Subscription;

/** What we tell other mods out of HelixCore, when it is there. */
@FunctionalInterface
public interface HelixCoreOffers {

    /** Closing takes it back. */
    Subscription start();
}
