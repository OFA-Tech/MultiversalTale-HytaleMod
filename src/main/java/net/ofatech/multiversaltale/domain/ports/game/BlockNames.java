package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Which block stands somewhere. Asked on the thread of that world. */
public interface BlockNames {

    /** The block's id; empty if this part of the world is not loaded. */
    Optional<String> at(Spot block);
}
