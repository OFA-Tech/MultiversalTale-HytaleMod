package net.ofatech.multiversaltale.api;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.sky.MoonNow;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.SeasonNow;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyEventNow;
import net.ofatech.multiversaltale.domain.model.sky.SkyForecast;
import net.ofatech.multiversaltale.domain.model.sky.WeatherKind;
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
     * @return when it is shown next; empty if it is not shown within the next 8,000 days. Nobody can know of an event
     *     started or stopped by hand, a weather fixed later, a changed setting or calendar, or a time command
     */
    Optional<LocalDateTime> next(String world, String event);

    /**
     * Every event of a world that runs now or begins within these game days, in the order of showing. What something else
     * covers all the time says what covers it.
     *
     * @param days from 1 to 100; more counts as 100
     */
    List<SkyForecast> forecast(String world, int days);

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
     * <p>Each event a mod adds gets its own switch in ControlCore's panel.
     *
     * @return starts and stops your event; close it to take the event out again
     */
    SkyEventHandle addEvent(String modId, int priority, SkyEvent event);

    /**
     * {@link #addEvent(String, int, SkyEvent)} with the text of a {@code sky_events} file.
     *
     * @throws IllegalArgumentException if the text is wrong
     */
    SkyEventHandle addEvent(String modId, int priority, String json);

    /**
     * Adds a kind of weather. A place has it if its sheet names its id in {@code planetWeather}. While its sky shows and a
     * player is there, {@link WeatherKind.Strike#strike} is called on the world's thread, about once in 20 seconds per player
     * at strength 1, on the ground within 8 blocks of them. A kind that says it hurts has that spot marked first and is called
     * 3 seconds later.
     *
     * <p>A kind that says it hurts is called only while the admin's "Weather hurts players" is on, one that says it breaks
     * blocks only while "Weather breaks blocks" is on, one that says both needs both, and neither is ever called in the main
     * world. Before a hurting kind strikes near a
     * player, that player is warned and has 60 seconds. <b>What your code really does cannot be checked</b>: say truthfully
     * what the kind does, leave creative and protected players alone, and change blocks only through ControlCore's
     * {@code blockChanges()}.
     *
     * <p>Five calls in a row that throw or take over 10 ms switch the kind off until its mod is loaded again or the server restarts. It goes away
     * with your mod. Of two with one id the higher priority wins, then the first; who passes a mod id is not checked.
     *
     * @param modId your mod's id; the kind's id must start with it and a colon
     * @return close it to take the kind out again
     */
    Subscription addWeatherKind(String modId, int priority, WeatherKind kind);

    /** The kinds this mod added. */
    List<WeatherKind> weatherKinds(String modId);

    /**
     * Adds a set of seasons, with the same rule for two mods as {@link #addEvent}. A place uses it if its sheet names it.
     *
     * @return close it to take the set out again
     */
    Subscription addSeasons(String modId, int priority, SeasonSet set);
}
