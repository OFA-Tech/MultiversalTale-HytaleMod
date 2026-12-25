package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.BlockChangesApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.domain.model.block.BlockActor;
import net.ofatech.multiversaltale.application.ghost.BlockRefusals;
import net.ofatech.multiversaltale.domain.model.PlayerId;

final class ControlCoreBlockRefusals {

    private ControlCoreBlockRefusals() {}

    static BlockRefusals connect() {
        return over(ControlCoreApi.get().blockChanges());
    }

    static BlockRefusals over(BlockChangesApi api) {
        return may -> api.guard(
                "multiversaltale",
                change -> change.actor().kind() != BlockActor.Kind.PLAYER
                        || change.actor()
                                .player()
                                .map(player -> may.test(PlayerId.of(player.value())))
                                .orElse(true))::close;
    }
}
