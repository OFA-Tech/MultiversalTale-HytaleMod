package net.ofatech.multiversaltale.domain.ports.place;

import net.ofatech.multiversaltale.domain.event.Subscription;

/** Tells other mods that a world's time is ours, so their commands leave it alone. */
public interface TimeKeeper {

    Subscription keep(String world);
}
