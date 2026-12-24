package net.ofatech.multiversaltale.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.api.MultiversalTaleEvents;
import net.ofatech.multiversaltale.api.RoomsApi;

@AutoService(MultiversalTaleApi.class)
public final class MultiversalTaleApiService implements MultiversalTaleApi {

    private final MultiversalTaleEvents events;
    private final RoomsApi rooms;

    public MultiversalTaleApiService(MultiversalTaleEvents events, RoomsApi rooms) {
        this.events = events;
        this.rooms = rooms;
    }

    @Override
    public MultiversalTaleEvents events() {
        return events;
    }

    @Override
    public RoomsApi rooms() {
        return rooms;
    }
}
