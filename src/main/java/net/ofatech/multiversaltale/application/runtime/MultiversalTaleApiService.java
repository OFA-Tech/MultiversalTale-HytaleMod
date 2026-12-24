package net.ofatech.multiversaltale.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.api.DangersApi;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.api.MultiversalTaleEvents;
import net.ofatech.multiversaltale.api.RoomsApi;
import net.ofatech.multiversaltale.api.SkyApi;

@AutoService(MultiversalTaleApi.class)
public final class MultiversalTaleApiService implements MultiversalTaleApi {

    private final MultiversalTaleEvents events;
    private final RoomsApi rooms;
    private final SkyApi sky;
    private final DangersApi dangers;

    public MultiversalTaleApiService(MultiversalTaleEvents events, RoomsApi rooms, SkyApi sky, DangersApi dangers) {
        this.events = events;
        this.rooms = rooms;
        this.sky = sky;
        this.dangers = dangers;
    }

    @Override
    public MultiversalTaleEvents events() {
        return events;
    }

    @Override
    public RoomsApi rooms() {
        return rooms;
    }

    @Override
    public SkyApi sky() {
        return sky;
    }

    @Override
    public DangersApi dangers() {
        return dangers;
    }
}
