package net.ofatech.multiversaltale.api;

import java.time.LocalDateTime;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.sky.MoonNow;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.SeasonNow;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyEventNow;
import net.ofatech.multiversaltale.domain.model.sky.WeatherNow;
import net.ofatech.multiversaltale.domain.result.Result;

/**
 * Seasons, the moon and the events in the sky of each world. Can be called from any thread and never loads or changes a world by
 * asking. All times are the world's own date and time.
 */
public interface SkyApi {

    /** Empty where there are no seasons. */
    Optional<SeasonNow> season(String world);

    /** Empty while nothing happens. */
    Optional<SkyEventNow> now(String world);

    /** The weather of the whole world, looked at once a second; empty for a world that is not open. Any thread. */
    Optional<WeatherNow> weather(String world);

    /**
     * @param event id of the event
     * @return when it begins next; empty if it does not come within the next 4,000 days
     */
    Optional<LocalDateTime> next(String world, String event);

    /**
     * Starts an event for a player, with the same checks as the button.
     *
     * @return why not, if it is refused
     */
    Result<Void> start(PlayerId player, String world, String event);

    /**
     * Ends the running event for a player, with the same checks as the button.
     *
     * @return why not, if it is refused
     */
    Result<Void> stop(PlayerId player, String world);

    /** Empty for a world without a moon. */
    Optional<MoonNow> moon(String world);

    /** When this phase is drawn next; empty if players never see it there. */
    Optional<LocalDateTime> nextPhase(String world, MoonPhase phase);

    /**
     * Adds an event. If two mods add the same id, the higher priority wins, then the mod that comes first in the alphabet.
     *
     * @param priority use 0 unless it is meant to replace another mod's
     * @return close it to take the event out again
     */
    Subscription addEvent(String modId, int priority, SkyEvent event);

    /**
     * Adds a set of seasons, with the same rule for two mods as {@link #addEvent}. A place uses it if its sheet names it.
     *
     * @return close it to take the set out again
     */
    Subscription addSeasons(String modId, int priority, SeasonSet set);
}
