package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * A player is about to enter a hidden layer or travel to a realm's own world. {@link #cancel} keeps them where they are.
 *
 * <p>Listeners are asked on the thread that asked to enter: answer at once and never block. One that throws cancels
 * nothing and is logged once for its mod.
 */
public final class RealmEntering implements DomainEvent {

    private final PlayerId player;
    private final String realm;
    private boolean cancelled;

    public RealmEntering(PlayerId player, String realm) {
        this.player = player;
        this.realm = realm;
    }

    public PlayerId player() {
        return player;
    }

    public String realm() {
        return realm;
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean cancelled() {
        return cancelled;
    }
}
