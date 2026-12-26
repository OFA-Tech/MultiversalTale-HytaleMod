package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Optional;
import net.ofatech.multiversaltale.api.RealmsApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;

@AutoService(RealmsApi.class)
public final class RealmsApiService implements RealmsApi {

    private final RealmModule realms;

    public RealmsApiService(RealmModule realms) {
        this.realms = realms;
    }

    @Override
    public Optional<String> of(PlayerId player) {
        return realms.of(player);
    }

    @Override
    public Entered enter(PlayerId player, String realm) {
        return realms.enter(player, realm);
    }

    @Override
    public boolean leave(PlayerId player) {
        return realms.leave(player);
    }

    @Override
    public Entered watch(PlayerId player, String realm) {
        return realms.watch(player, realm);
    }

    @Override
    public boolean unwatch(PlayerId player) {
        return realms.unwatch(player);
    }

    @Override
    public Optional<String> watching(PlayerId player) {
        return realms.watching(player);
    }
}
