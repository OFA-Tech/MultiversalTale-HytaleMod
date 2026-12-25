package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Who is a ghost. Can be called from any thread. Your mod's own commands and powers should refuse a ghost. */
public interface GhostsApi {

    boolean isGhost(PlayerId player);
}
