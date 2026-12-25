package net.ofatech.multiversaltale.domain.ports.game;

import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** The floor a new station starts with. */
public interface StationDeck {

    /** Places a 7 by 7 floor around this block in an open world. False if it could not. */
    CompletableFuture<Boolean> place(Spot middle);

    /** Takes it away again, for a station that was never paid. */
    CompletableFuture<Void> remove(Spot middle);
}
