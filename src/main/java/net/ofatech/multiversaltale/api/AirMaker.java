package net.ofatech.multiversaltale.api;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.room.Cell;

/**
 * Runs machines of your own that fill rooms, for example with power. Offer it through ControlCore's links, and give the block
 * our component in its file:
 *
 * <pre>{@code
 * "BlockEntity": { "Components": { "MultiversalTaleAirMaker": { "RunByMod": true } } }
 * }</pre>
 *
 * The machine then gets the search, the states, the page, the owner and the warnings of the basic one. Asked once a second for
 * each loaded machine, on the thread of its world. Without an answer, or if you fail, the machine counts as switched off, so a
 * full room keeps its air for 5 more minutes.
 */
@FunctionalInterface
public interface AirMaker {

    /**
     * @return how many blocks of air it can fill now, at most 32,768; 0 if it does not run; empty if it is not yours
     */
    Optional<Integer> airLimit(String world, Cell machine);
}
