package net.ofatech.multiversaltale.api;

import java.util.Set;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * Who is in a group with a player, for mods with parties, clans or crews. Offer it through ControlCore's links. These
 * players get the player's emergency calls, with the position, so leave out anyone the player does not trust. All
 * answers are used together. Can be called from any thread.
 */
@FunctionalInterface
public interface GroupSource {

    /** Online or not; it may include the player. */
    Set<PlayerId> membersWith(PlayerId player);
}
