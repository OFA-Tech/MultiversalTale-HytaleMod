package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Other players' land. */
@FunctionalInterface
public interface Claims {

    /** True on land nobody claimed. */
    boolean mayUse(PlayerId player, Spot spot);
}
