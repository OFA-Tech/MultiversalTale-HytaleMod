package net.ofatech.multiversaltale.domain.model.room;

import java.util.List;

/**
 * What a machine's page shows.
 *
 * @param secondsLeft until the room is full or its air is gone, or 0
 * @param size blocks in the room, or 0 while none is known
 * @param way from the machine to where the air gets out; empty for a closed room
 */
public record RoomStatus(RoomState state, int secondsLeft, int size, int limit, int reach, List<Cell> way) {}
