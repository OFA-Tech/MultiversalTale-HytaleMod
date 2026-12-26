package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.PlayerMovementApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;
import net.ofatech.multiversaltale.domain.ports.system.Log;

final class ControlCorePlayerMovement implements PlayerMovement {

    private static final String MOD = "OFATech:MultiversalTale";

    private final PlayerMovementApi movement;
    private final Log log;
    private final LongSupplier nanos;
    private final Map<PlayerId, Freeze> freezes = new ConcurrentHashMap<>();
    private volatile boolean warned;

    private record Freeze(long asked, boolean frozen) {}

    ControlCorePlayerMovement(PlayerMovementApi movement, Log log, LongSupplier nanos) {
        this.movement = movement;
        this.log = log;
        this.nanos = nanos;
    }

    static PlayerMovement connect(Log log) {
        return new ControlCorePlayerMovement(ControlCoreApi.get().playerMovement(), log, System::nanoTime);
    }

    @Override
    public boolean frozen(PlayerId player) {
        // Asked every tick of a floating player, and ControlCore rebuilds its settings to answer.
        long now = nanos.getAsLong();
        Freeze kept = freezes.get(player);
        if (kept == null || now - kept.asked() >= TimeUnit.SECONDS.toNanos(1)) {
            var id = net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
            kept = new Freeze(
                    now, movement.effective(id, PlayerMovementApi.Stat.SPEED).frozen());
            freezes.put(player, kept);
        }
        return kept.frozen();
    }

    @Override
    public void jump(PlayerId player, double factor) {
        var id = net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
        if (factor == 1) {
            movement.remove(MOD, "gravity", id, PlayerMovementApi.Stat.JUMP);
            return;
        }
        // Setting the same factor again would re-send the player's movement.
        boolean held = movement.list(id).stream()
                .anyMatch(one ->
                        one.modId().equals(MOD) && one.stat() == PlayerMovementApi.Stat.JUMP && one.factor() == factor);
        if (held) {
            return;
        }
        var set = movement.set(MOD, "gravity", id, PlayerMovementApi.Stat.JUMP, factor);
        if (!set.isSuccess() && !warned) {
            warned = true;
            log.warn("ControlCore refused the jump of a place, so players jump as usual there: " + set);
        }
    }
}
