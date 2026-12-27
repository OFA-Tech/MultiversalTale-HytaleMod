package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** What we tell other mods out of HelixCore, when it is there, and what we ask it. */
public interface HelixCoreOffers {

    /** Closing takes it back. */
    Subscription start();

    /** Whether a player, or a group of players, answers for the creature with this entity id. */
    boolean answeredFor(UUID body);

    /**
     * The player's standing for this id, or empty when HelixCore is missing, too old, or the standing is not
     * registered.
     */
    Optional<Double> standing(PlayerId player, String id);

    /** The ids of every registered standing; empty when HelixCore cannot answer: not running, too old or failing. */
    Optional<Set<String>> registeredStandings();
}
