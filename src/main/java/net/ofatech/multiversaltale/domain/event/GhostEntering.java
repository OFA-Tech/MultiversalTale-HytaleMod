package net.ofatech.multiversaltale.domain.event;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * A player who just died is about to stay as a ghost. {@link #cancel} leaves them an ordinary death.
 *
 * <p>Listeners are asked on the world's thread, at the moment of the death: answer at once and never block. One that
 * throws cancels nothing and is logged once for its mod.
 */
public final class GhostEntering implements DomainEvent {

    private final PlayerId player;
    private boolean cancelled;

    public GhostEntering(PlayerId player) {
        this.player = player;
    }

    public PlayerId player() {
        return player;
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean cancelled() {
        return cancelled;
    }
}
