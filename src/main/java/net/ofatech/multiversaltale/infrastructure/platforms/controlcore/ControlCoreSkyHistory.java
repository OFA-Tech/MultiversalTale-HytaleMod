package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Optional;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.HistoryApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.SkyHistory;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Writes them into ControlCore's History. It takes 30 entries a minute and 2000 a day, and refuses the rest. */
public final class ControlCoreSkyHistory implements SkyHistory {

    private static final String MOD = "OFATech:MultiversalTale";

    private final HistoryApi history;
    private final Log log;

    public ControlCoreSkyHistory(HistoryApi history, Log log) {
        this.history = history;
        this.log = log;
    }

    static SkyHistory connect(Log log) {
        return new ControlCoreSkyHistory(ControlCoreApi.get().history(), log);
    }

    @Override
    public void started(PlayerId player, String world, String event) {
        record(player, world, "multiversaltale.history.sky_started", "Started the sky event {event}", event);
    }

    @Override
    public void stopped(PlayerId player, String world, String event) {
        record(player, world, "multiversaltale.history.sky_stopped", "Stopped the sky event {event}", event);
    }

    private void record(PlayerId player, String world, String key, String fallback, String event) {
        try {
            var answer = history.record(
                    MOD,
                    Optional.of(net.ofatech.controlcore.domain.model.PlayerId.of(player.value())),
                    "world:" + world,
                    Text.key(key, fallback).with("event", event),
                    "",
                    "",
                    false);
            if (answer.isFailure()) {
                log.warn("History did not take a sky entry: " + answer.error().code());
            }
        } catch (RuntimeException | LinkageError e) {
            log.error("History could not take a sky entry", e);
        }
    }
}
