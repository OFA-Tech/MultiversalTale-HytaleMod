package net.ofatech.multiversaltale.domain.event;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * A player is about to travel to a place; nothing has been paid, moved or opened yet. {@link #cancel} keeps them where
 * they are. The way back is never asked about.
 *
 * <p>Each listener gets an event of its own, on a thread of its own, not the world's, and has one second. One that takes
 * longer or throws cancels nothing and is logged once. Do not charge or change anything here: the trip can still fail.
 */
public final class PlaceEntering implements DomainEvent {

    private final PlayerId player;
    private final String place;
    private volatile String reason;

    public PlaceEntering(PlayerId player, String place) {
        this.player = player;
        this.place = place;
    }

    public PlayerId player() {
        return player;
    }

    /** Id of the place. */
    public String place() {
        return place;
    }

    /** @param reason what the player reads, in their language; blank for a plain sentence of ours */
    public void cancel(String reason) {
        this.reason = reason == null ? "" : reason;
    }

    /** The reason, if it was cancelled. */
    public Optional<String> cancelled() {
        return Optional.ofNullable(reason);
    }
}
