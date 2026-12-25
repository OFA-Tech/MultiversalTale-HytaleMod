package net.ofatech.helixcore.api;

import java.util.List;
import net.ofatech.helixcore.domain.model.world.Calendar;

/** See {@link HelixCoreApi}. */
public interface CalendarApi {

    List<Calendar.Season> seasons();
}
