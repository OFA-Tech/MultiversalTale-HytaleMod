package net.ofatech.multiversaltale.application.ghost;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.api.GhostsApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;

@AutoService(GhostsApi.class)
public final class GhostsApiService implements GhostsApi {

    private final GhostModule ghosts;

    public GhostsApiService(GhostModule ghosts) {
        this.ghosts = ghosts;
    }

    @Override
    public boolean isGhost(PlayerId player) {
        return ghosts.isGhost(player);
    }
}
