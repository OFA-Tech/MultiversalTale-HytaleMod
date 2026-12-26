package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.ofatech.controlcore.api.PlayerAct;
import net.ofatech.controlcore.api.PlayerActsApi;
import net.ofatech.controlcore.api.PlayerGuard;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.PlayerId;
import org.junit.jupiter.api.Test;

class ControlCoreActGuardsTest {

    @Test
    void aHeldPlayerIsStoppedFromEveryActReadsWhyAndKeepsTheWayOut() {
        List<PlayerGuard> guards = new ArrayList<>();
        List<Object> registered = new ArrayList<>();
        PlayerActsApi api = (PlayerActsApi) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {PlayerActsApi.class}, (proxy, method, args) -> {
                    assertThat(method.getName()).isEqualTo("guard");
                    registered.add(args[0]);
                    guards.add((PlayerGuard) args[1]);
                    registered.add(args[2]);
                    return (Subscription) guards::clear;
                });
        PlayerId ana = PlayerId.of(UUID.randomUUID());
        PlayerId bo = PlayerId.of(UUID.randomUUID());

        var subscription = ControlCoreActGuards.over(api, (player, key) -> key + " " + player.value())
                .guard(player -> player.value().equals(ana.value()), "why", "ghost");

        assertThat(registered).containsExactly("multiversaltale", Set.of("ghost"));
        PlayerGuard guard = guards.getFirst();
        for (PlayerAct act : PlayerAct.values()) {
            assertThat(guard.mayAct(ana, act)).as(act.name()).isFalse();
            assertThat(guard.mayAct(bo, act)).as(act.name()).isTrue();
        }
        assertThat(guard.reason(ana, PlayerAct.TRAVEL)).contains("why " + ana.value());
        subscription.close();
        assertThat(guards).isEmpty();
    }
}
