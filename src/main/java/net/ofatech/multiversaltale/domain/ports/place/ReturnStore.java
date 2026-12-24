package net.ofatech.multiversaltale.domain.ports.place;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Keeps where each player goes back to, also while they are offline. */
public interface ReturnStore {

    Optional<Spot> find(PlayerId player);

    /** False if it could not be kept in a way that survives a crash. */
    boolean save(PlayerId player, Spot point);

    void erase(PlayerId player);
}
