package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.ofatech.controlcore.api.BlockChangesApi;
import net.ofatech.controlcore.api.BlockGuard;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.block.BlockActor;
import net.ofatech.controlcore.domain.model.block.BlockChange;
import net.ofatech.controlcore.domain.model.block.BlockSpot;
import org.junit.jupiter.api.Test;

class ControlCoreBlockRefusalsTest {

    @Test
    void onlyAPlayersOwnChangeIsAskedAbout() {
        List<BlockGuard> guards = new ArrayList<>();
        BlockChangesApi api = (BlockChangesApi) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {BlockChangesApi.class}, (proxy, method, args) -> {
                    assertThat(method.getName()).isEqualTo("guard");
                    guards.add((BlockGuard) args[1]);
                    return (Subscription) guards::clear;
                });
        PlayerId ana = PlayerId.of(UUID.randomUUID());
        BlockSpot spot = new BlockSpot("a", 0, 0, 0);

        var subscription =
                ControlCoreBlockRefusals.over(api).guard(who -> !who.value().equals(ana.value()));

        BlockGuard guard = guards.getFirst();
        assertThat(guard.mayChange(change(BlockActor.player("other", ana), spot)))
                .isFalse();
        assertThat(guard.mayChange(change(BlockActor.player("other", PlayerId.of(UUID.randomUUID())), spot)))
                .isTrue();
        assertThat(guard.mayChange(change(BlockActor.machine("other", Optional.of(ana), spot), spot)))
                .isTrue();
        assertThat(guard.mayChange(change(BlockActor.nature("other"), spot))).isTrue();
        subscription.close();
        assertThat(guards).isEmpty();
    }

    private static BlockChange change(BlockActor actor, BlockSpot spot) {
        return new BlockChange(BlockChange.Kind.BREAK, actor, spot, "Rock", Set.of(spot));
    }
}
