package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.ofatech.controlcore.api.TeleportGuard;
import net.ofatech.controlcore.api.TeleportRequestsApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.block.BlockSpot;
import net.ofatech.multiversaltale.application.place.TeleportRequests;
import org.junit.jupiter.api.Test;

class ControlCoreTeleportRequestsTest {

    @Test
    void theGuardAsksForTheOneWhoTravelsAndTheTwoWorlds() {
        List<TeleportGuard> guards = new ArrayList<>();
        TeleportRequestsApi api = (TeleportRequestsApi) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {TeleportRequestsApi.class}, (proxy, method, args) -> {
                    assertThat(method.getName()).isEqualTo("guard");
                    guards.add((TeleportGuard) args[1]);
                    return (Subscription) guards::clear;
                });
        List<String> asked = new ArrayList<>();
        PlayerId ana = PlayerId.of(java.util.UUID.randomUUID());
        PlayerId bo = PlayerId.of(java.util.UUID.randomUUID());

        var subscription = ControlCoreTeleportRequests.over(api).guard(new TeleportRequests.Rule() {
            @Override
            public boolean mayTravel(
                    net.ofatech.multiversaltale.domain.model.PlayerId who,
                    net.ofatech.multiversaltale.domain.model.PlayerId other,
                    String from,
                    String to) {
                asked.add(who.value() + " " + other.value() + " " + from + " " + to);
                return false;
            }

            @Override
            public Optional<String> reasonFor(net.ofatech.multiversaltale.domain.model.PlayerId who, String from) {
                return Optional.of("because " + who.value() + " " + from);
            }
        });

        boolean may = guards.getFirst().mayTravel(ana, bo, new BlockSpot("a", 0, 0, 0), new BlockSpot("b", 0, 0, 0));
        assertThat(may).isFalse();
        assertThat(asked).containsExactly(ana.value() + " " + bo.value() + " a b");
        assertThat(guards.getFirst().reasonFor(ana, new BlockSpot("a", 0, 0, 0)))
                .contains("because " + ana.value() + " a");
        subscription.close();
        assertThat(guards).isEmpty();
    }
}
