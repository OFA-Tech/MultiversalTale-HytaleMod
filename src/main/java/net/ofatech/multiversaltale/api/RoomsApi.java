package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.result.Result;

/** Rooms that hold air. Never starts a search. */
public interface RoomsApi {

    /**
     * What the rooms say about this spot. {@link RoomAir#NONE} says nothing about the air of the place itself. It reads blocks,
     * so call it only on the thread of the spot's world.
     */
    RoomAir at(Spot spot);

    /**
     * Switches an Air Maker for a player, with the same checks as a click on its page. Can be called from any thread.
     *
     * @param machine anywhere in the machine's block
     * @return why not, if it is refused
     */
    Result<Void> switchMachine(PlayerId player, Spot machine, boolean on);
}
