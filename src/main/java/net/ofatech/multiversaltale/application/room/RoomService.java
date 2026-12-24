package net.ofatech.multiversaltale.application.room;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.api.RoomsApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.result.Result;

@AutoService(RoomsApi.class)
public final class RoomService implements RoomsApi {

    private final Rooms rooms;
    private final AirMakers makers;

    public RoomService(Rooms rooms, AirMakers makers) {
        this.rooms = rooms;
        this.makers = makers;
    }

    @Override
    public RoomAir at(Spot spot) {
        return rooms.around(spot);
    }

    @Override
    public Result<Void> switchMachine(PlayerId player, Spot machine, boolean on) {
        return makers.switchTo(player, machine.world(), Rooms.cell(machine), on);
    }
}
