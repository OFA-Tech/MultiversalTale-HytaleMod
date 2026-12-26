package net.ofatech.multiversaltale.domain.ports.game;

import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** The floor a new station starts with. */
public interface StationDeck {

    enum Outcome {
        PLACED,
        /** Something is there already; nothing was written. */
        TAKEN,
        /** The land could not be read or written; nothing was written. */
        UNKNOWN
    }

    /** Places a 7 by 7 floor around this block, only where all of it is empty. */
    CompletableFuture<Outcome> place(Spot middle);

    /** Takes away what was placed, for a station that was never paid. */
    CompletableFuture<Void> remove(Spot middle);
}
