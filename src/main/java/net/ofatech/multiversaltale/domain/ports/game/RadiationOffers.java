package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** What ScienceCore, which keeps the radiation dose, learns from us and tells us. */
public interface RadiationOffers {

    /** Closing takes it back. */
    Subscription start(Source source);

    /** Asked on any thread. */
    interface Source {

        /** mSv per day where the player is, after the roof; empty if unknown, which is not 0. */
        Optional<Double> millisievertPerDay(PlayerId player);

        /** How much the worn suit stops, from 0 to 1. */
        double suitCover(PlayerId player);

        /** An admin cleared the player's dose. */
        void cleared(PlayerId player);
    }
}
