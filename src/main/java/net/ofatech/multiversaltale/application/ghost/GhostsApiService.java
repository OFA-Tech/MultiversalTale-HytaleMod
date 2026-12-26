package net.ofatech.multiversaltale.application.ghost;

import com.google.auto.service.AutoService;
import java.util.concurrent.CompletableFuture;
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

    @Override
    public CompletableFuture<Revived> revive(PlayerId player) {
        return ghosts.revive(player);
    }
}
