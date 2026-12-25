package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.event.Subscription;

/** Where players find their stations without typing a command. */
public interface StationPage {

    Subscription show(StationMenu menu);
}
