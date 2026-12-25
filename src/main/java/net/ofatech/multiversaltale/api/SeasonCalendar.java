package net.ofatech.multiversaltale.api;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;

/**
 * A calendar of another mod, such as HelixCore's. Offer it through ControlCore's links. It decides the season in the main
 * world, counted from day 0; a season named like one of ours takes its crop number. Asked about once a second on no
 * particular thread, so answer from memory.
 */
@FunctionalInterface
public interface SeasonCalendar {

    /** @return every season of one year in order; empty when nobody wrote a calendar for this server */
    List<CalendarSeason> seasons();
}
