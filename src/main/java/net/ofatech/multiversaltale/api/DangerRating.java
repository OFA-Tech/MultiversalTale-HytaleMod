package net.ofatech.multiversaltale.api;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Rating;

/**
 * How a player stands up to a danger, for mods with races, genes or powers. Offer it through ControlCore's links. The
 * first one with something to say counts: the higher link priority, then the mod id first in the alphabet. Asked on the
 * thread of the player's world, at most once a second for each player and danger while the danger reaches the player,
 * once more in that second just before {@link #exposed} when the answer was {@link Rating#STRONGER}, and when the player
 * looks at a place's details, which mark the dangers there. That world waits for the answer, so answer from memory:
 * never read a file or wait for another world. A source that throws counts as not there: the next one is asked, and
 * without any answer the rating is Normal. One that throws or takes over 10 ms five calls in a row is not asked again
 * until its mod is loaded again or the server restarts, and counts as not there too.
 */
@FunctionalInterface
public interface DangerRating {

    /** @return empty if you have nothing to say about this player and this danger */
    Optional<Rating> rating(PlayerId player, String danger);

    /**
     * Called each second, right after your {@link #rating} said {@link Rating#STRONGER}, while the danger reaches the
     * player. What stronger gives is yours to decide; when the calls stop, the exposure is over.
     *
     * @param strength from 0 to 1: how strong the danger is where the player is, less what their suit covers
     */
    default void exposed(PlayerId player, String danger, double strength) {}
}
