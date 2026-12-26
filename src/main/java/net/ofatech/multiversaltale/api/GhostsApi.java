package net.ofatech.multiversaltale.api;

import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Who is a ghost. Can be called from any thread. Your mod's own commands and powers should refuse a ghost. */
public interface GhostsApi {

    boolean isGhost(PlayerId player);

    /**
     * Ends the player's ghost through Hytale's own respawn, as {@code /ghost return} does. No right is asked: your mod
     * decides who may.
     */
    CompletableFuture<Revived> revive(PlayerId player);

    enum Revived {
        REVIVED,
        NOT_A_GHOST,
        /** Nothing changed, they are still a ghost: they left first, or the game would not let them out. */
        NOT_ONLINE
    }
}
