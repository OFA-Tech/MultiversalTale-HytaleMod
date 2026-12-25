package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Optional;
import net.ofatech.multiversaltale.api.SpaceApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.SpaceState;

@AutoService(SpaceApi.class)
public final class SpaceApiService implements SpaceApi {

    private final SpaceModule space;
    private final DriftModule drifting;
    private final CallModule calls;
    private final RescueModule rescue;
    private final GiveUpModule givingUp;
    private final PlacesModule places;

    public SpaceApiService(
            SpaceModule space,
            DriftModule drifting,
            CallModule calls,
            RescueModule rescue,
            GiveUpModule givingUp,
            PlacesModule places) {
        this.space = space;
        this.drifting = drifting;
        this.calls = calls;
        this.rescue = rescue;
        this.givingUp = givingUp;
        this.places = places;
    }

    @Override
    public SpaceState state(PlayerId player) {
        return space.state(player);
    }

    @Override
    public boolean call(PlayerId player, To to) {
        CallModule.To chosen = to == To.GROUP ? CallModule.To.GROUP : CallModule.To.NEAR;
        return calls.call(player, Optional.of(chosen)) == CallModule.Answer.SENT;
    }

    @Override
    public String returnHome(PlayerId player) {
        return places.backAsSurvivor(player);
    }

    @Override
    public boolean giveUp(PlayerId player) {
        return givingUp.now(player) == GiveUpModule.Answer.OK;
    }

    @Override
    public boolean shareAir(PlayerId from, PlayerId to) {
        return rescue.shareAir(from, to) == RescueModule.Answer.SHARED;
    }

    @Override
    public boolean pull(PlayerId from, PlayerId to) {
        return rescue.pull(from, to) == RescueModule.Answer.PULLING;
    }

    @Override
    public void push(PlayerId player, Vec change) {
        drifting.push(player, change);
    }
}
