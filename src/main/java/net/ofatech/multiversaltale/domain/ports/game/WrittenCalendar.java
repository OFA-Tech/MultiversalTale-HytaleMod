package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;

/** The calendar another mod wrote for this server. It decides the season in the main world; empty when nobody wrote one. */
public interface WrittenCalendar {

    List<CalendarSeason> seasons();
}
