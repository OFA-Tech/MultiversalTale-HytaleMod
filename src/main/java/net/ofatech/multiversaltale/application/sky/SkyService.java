package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.time.LocalDateTime;
import java.util.Optional;
import net.ofatech.multiversaltale.api.SkyApi;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.sky.MoonNow;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.SeasonNow;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyEventNow;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

/** shortcut: only new entries work, the questions about a world get their answers with the clocks of the worlds. */
@AutoService(SkyApi.class)
public final class SkyService implements SkyApi {

    private static final Error NOT_YET = Error.unavailable("Sky.NotYet", "Sky events do not run yet");

    private final SkyEntries entries;

    public SkyService(SkyEntries entries) {
        this.entries = entries;
    }

    @Override
    public Optional<SeasonNow> season(String world) {
        return Optional.empty();
    }

    @Override
    public Optional<SkyEventNow> now(String world) {
        return Optional.empty();
    }

    @Override
    public Optional<LocalDateTime> next(String world, String event) {
        return Optional.empty();
    }

    @Override
    public Result<Void> start(PlayerId player, String world, String event) {
        return Result.failure(NOT_YET);
    }

    @Override
    public Result<Void> stop(PlayerId player, String world) {
        return Result.failure(NOT_YET);
    }

    @Override
    public Optional<MoonNow> moon(String world) {
        return Optional.empty();
    }

    @Override
    public Optional<LocalDateTime> nextPhase(String world, MoonPhase phase) {
        return Optional.empty();
    }

    @Override
    public Subscription addEvent(String modId, int priority, SkyEvent event) {
        return entries.events().add(modId, priority, event);
    }

    @Override
    public Subscription addSeasons(String modId, int priority, SeasonSet set) {
        return entries.seasons().add(modId, priority, set);
    }
}
