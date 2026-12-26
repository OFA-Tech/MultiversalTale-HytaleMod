package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.api.LaunchBasesApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BaseResult;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;

@AutoService(LaunchBasesApi.class)
public final class LaunchBaseService implements LaunchBasesApi {

    private final LaunchBaseModule bases;

    public LaunchBaseService(LaunchBaseModule bases) {
        this.bases = bases;
    }

    @Override
    public List<LaunchBase> list() {
        return bases.list();
    }

    @Override
    public CompletableFuture<BaseResult> place(PlayerId actor) {
        return bases.place(actor);
    }

    @Override
    public CompletableFuture<BaseResult> remove(PlayerId actor, boolean confirmed) {
        return bases.remove(actor, confirmed);
    }
}
