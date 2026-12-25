package net.ofatech.multiversaltale.api;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;

/**
 * A calendar of another mod, such as HelixCore's. Offer it through ControlCore's links. It decides the season in the main
 * world, counted from day 0; a season named like one of ours takes its crop number. Asked about once a second, and
 * earlier if a season is needed before the first of those, on no particular thread, so answer from memory. An exception
 * keeps the last answer; return an empty list to hand the seasons back. Of several calendars only one counts: the higher
 * link priority, then the mod id first in the alphabet.
 */
@FunctionalInterface
public interface SeasonCalendar {

    /** @return every season of one year in order; empty when nobody wrote a calendar for this server */
    List<CalendarSeason> seasons();
}
