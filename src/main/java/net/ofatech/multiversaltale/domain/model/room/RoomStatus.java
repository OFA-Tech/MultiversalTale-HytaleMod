package net.ofatech.multiversaltale.domain.model.room;

import java.util.List;

/**
 * What a machine's page shows.
 *
 * @param secondsLeft until the room is full or its air is gone, or 0
 * @param size blocks in the room, or 0 while none is known
 * @param way from the machine to where the air gets out; empty for a closed room
 * @param toSky whether there is only sky above the end of that way
 * @param on whether the machine is switched on, which a leaking one may not be
 * @param kept whether another machine keeps the air around this one
 */
public record RoomStatus(
        RoomState state,
        int secondsLeft,
        int size,
        int limit,
        int reach,
        List<Cell> way,
        boolean toSky,
        boolean on,
        boolean kept) {}
