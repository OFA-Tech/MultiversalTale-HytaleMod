package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Suit;

public interface SuitWearer {

    PlayerId player();

    /** The suit the player wears, not one they carry. */
    Optional<Suit> suit();

    /** Sets the seconds of breathing left in the worn suit. */
    void keepGas(double seconds);
}
