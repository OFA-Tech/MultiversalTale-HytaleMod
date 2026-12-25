package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.api.SuitsApi;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.SuitKind;
import net.ofatech.multiversaltale.domain.model.danger.SuitKinds;

@AutoService(SuitsApi.class)
public final class Suits implements SuitsApi {

    private final SuitKinds kinds;

    public Suits(SuitKinds kinds) {
        this.kinds = kinds;
    }

    @Override
    public Subscription register(String modId, int priority, SuitKind suit) {
        return kinds.register(modId, priority, suit);
    }
}
