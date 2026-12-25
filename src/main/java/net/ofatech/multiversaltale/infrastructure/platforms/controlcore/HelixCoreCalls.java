package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import net.ofatech.helixcore.api.HelixCoreApi;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;

/** The only class that names HelixCore's types: touch it only from the link with HelixCore. */
final class HelixCoreCalls {

    private HelixCoreCalls() {}

    /** Can wait for HelixCore to write a file, so never call it from a turn. */
    static boolean has(String flag) {
        return HelixCoreApi.get().flags().has(flag);
    }

    /** Answered from HelixCore's memory. Empty with no calendar. */
    static List<CalendarSeason> seasons() {
        return HelixCoreApi.get().calendar().seasons().stream()
                .map(season -> new CalendarSeason(season.name(), season.days()))
                .toList();
    }
}
