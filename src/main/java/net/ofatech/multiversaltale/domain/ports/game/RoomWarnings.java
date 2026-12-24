package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;

/** Tells a player inside a room that its air is running out. */
public interface RoomWarnings {

    void show(PlayerId player, RoomEnd end);

    /** The room is safe again, or its air is gone, or the player left it. */
    void hide(PlayerId player);
}
