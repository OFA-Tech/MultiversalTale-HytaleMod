package net.ofatech.multiversaltale.api;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * Whether something is reached for a player, which ends a zone's "until". Offer it through ControlCore's links. One yes is
 * enough. Asked every second on the thread of the player's world, for players inside such a zone. A source that throws or
 * takes over 10 ms five calls in a row is not asked again until its mod is loaded again or the server restarts.
 */
@FunctionalInterface
public interface ProgressSource {

    /** @return empty if the name means nothing to you; a zone nobody answers for does nothing */
    Optional<Boolean> reached(PlayerId player, String name);
}
