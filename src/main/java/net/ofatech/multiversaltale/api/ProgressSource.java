package net.ofatech.multiversaltale.api;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * Whether something is reached for a player, which ends a zone's "until". Offer it through ControlCore's links. One yes is
 * enough. Asked on the thread of the player's world, at most once a second for each player and name, and only while the
 * player is in such a zone and its danger can do something to them. That world waits for the answer, so answer from
 * memory: a call that never returns holds it. A source that throws or takes over 10 ms five calls in a row is not asked
 * again until its mod is loaded again or the server restarts.
 */
@FunctionalInterface
public interface ProgressSource {

    /** @return empty if the name means nothing to you; a zone nobody answers for does nothing */
    Optional<Boolean> reached(PlayerId player, String name);
}
