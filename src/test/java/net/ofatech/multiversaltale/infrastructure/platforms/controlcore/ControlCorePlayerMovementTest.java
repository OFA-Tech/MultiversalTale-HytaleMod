package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.ofatech.controlcore.api.PlayerMovementApi;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** ControlCore rebuilds its settings to answer and re-sends a player's movement on every set. */
class ControlCorePlayerMovementTest {

    private final PlayerId player = PlayerId.of(UUID.randomUUID());
    private final List<String> calls = new ArrayList<>();
    private final List<Object> held = new ArrayList<>();
    private boolean frozen;
    private long nanos;

    private final PlayerMovement movement = new ControlCorePlayerMovement(api(), new RecordingLog(), () -> nanos);

    @Test
    void aFreezeAnswerIsKeptForASecond() {
        assertThat(movement.frozen(player)).isFalse();
        frozen = true;
        nanos = TimeUnit.MILLISECONDS.toNanos(999);
        assertThat(movement.frozen(player)).isFalse();
        assertThat(calls).containsExactly("effective");

        nanos = TimeUnit.SECONDS.toNanos(1);
        assertThat(movement.frozen(player)).isTrue();
        assertThat(calls).containsExactly("effective", "effective");
    }

    @Test
    void aJumpControlCoreAlreadyHoldsIsNotSetAgain() {
        movement.jump(player, 2);
        movement.jump(player, 2);
        movement.jump(player, 3);

        assertThat(calls).containsExactly("set", "set");
    }

    private PlayerMovementApi api() {
        return (PlayerMovementApi) Proxy.newProxyInstance(
                PlayerMovementApi.class.getClassLoader(),
                new Class<?>[] {PlayerMovementApi.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "effective" -> {
                        calls.add("effective");
                        yield new PlayerMovementApi.Effective(
                                (PlayerMovementApi.Stat) args[1], 100, frozen, List.of(), 1);
                    }
                    case "list" -> List.copyOf(held);
                    case "set" -> {
                        calls.add("set");
                        held.clear();
                        held.add(new PlayerMovementApi.Multiplier(
                                (String) args[0],
                                (String) args[1],
                                (net.ofatech.controlcore.domain.model.PlayerId) args[2],
                                (PlayerMovementApi.Stat) args[3],
                                (double) args[4]));
                        yield Result.success(null);
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
