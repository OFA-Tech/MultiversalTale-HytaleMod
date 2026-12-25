package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.time.LocalDateTime;
import java.util.List;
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
import net.ofatech.multiversaltale.domain.model.sky.WeatherKind;
import net.ofatech.multiversaltale.domain.model.sky.WeatherNow;
import net.ofatech.multiversaltale.domain.result.Result;

@AutoService(SkyApi.class)
public final class SkyService implements SkyApi {

    private final SkyEntries entries;

    private final SkyRunner runner;

    public SkyService(SkyEntries entries, SkyRunner runner) {
        this.entries = entries;
        this.runner = runner;
    }

    @Override
    public Optional<SeasonNow> season(String world) {
        return runner.season(world);
    }

    @Override
    public Optional<SkyEventNow> now(String world) {
        return runner.now(world);
    }

    @Override
    public Optional<WeatherNow> weather(String world) {
        return runner.weather(world);
    }

    @Override
    public Optional<LocalDateTime> next(String world, String event) {
        return runner.next(world, event);
    }

    @Override
    public Result<Void> start(PlayerId player, String world, String event) {
        return runner.start(player, world, event);
    }

    @Override
    public Result<Void> stop(PlayerId player, String world) {
        return runner.stop(player, world);
    }

    @Override
    public Optional<MoonNow> moon(String world) {
        return runner.moon(world);
    }

    @Override
    public Optional<LocalDateTime> nextPhase(String world, MoonPhase phase) {
        return runner.nextPhase(world, phase);
    }

    @Override
    public Subscription addEvent(String modId, int priority, SkyEvent event) {
        return entries.events().add(modId, priority, event);
    }

    @Override
    public Subscription addWeatherKind(String modId, int priority, WeatherKind kind) {
        return entries.kinds().add(modId, priority, kind);
    }

    @Override
    public List<WeatherKind> weatherKinds(String modId) {
        return entries.kinds().of(modId);
    }

    @Override
    public Subscription addSeasons(String modId, int priority, SeasonSet set) {
        return entries.seasons().add(modId, priority, set);
    }
}
