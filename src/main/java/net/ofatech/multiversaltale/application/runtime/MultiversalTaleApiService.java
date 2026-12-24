package net.ofatech.multiversaltale.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.api.MultiversalTaleEvents;

@AutoService(MultiversalTaleApi.class)
public final class MultiversalTaleApiService implements MultiversalTaleApi {

    private final MultiversalTaleEvents events;

    public MultiversalTaleApiService(MultiversalTaleEvents events) {
        this.events = events;
    }

    @Override
    public MultiversalTaleEvents events() {
        return events;
    }
}
