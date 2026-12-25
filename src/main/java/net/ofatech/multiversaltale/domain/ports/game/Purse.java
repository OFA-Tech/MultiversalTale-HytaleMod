package net.ofatech.multiversaltale.domain.ports.game;

import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** What a player carries, to pay with. */
public interface Purse {

    /** Whether they carry this much. From the thread of their world. */
    boolean has(PlayerId player, int ironBars, int copperBars);

    /** Takes all of it or nothing, on the thread of their world. False if nothing was taken. */
    CompletableFuture<Boolean> take(PlayerId player, int ironBars, int copperBars);
}
