package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.event.Subscription;

/** Where players find our screens without typing a command. */
public interface MenuPage {

    Subscription show(Menu menu);
}
