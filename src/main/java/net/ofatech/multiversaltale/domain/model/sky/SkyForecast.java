package net.ofatech.multiversaltale.domain.model.sky;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * One event that is due.
 *
 * @param start when it is first shown; if something covers it all the time, when it is due
 * @param coveredBy what keeps it from ever being shown
 */
public record SkyForecast(SkyEvent event, LocalDateTime start, LocalDateTime end, Optional<SkyEvent> coveredBy) {

    /** The same in days of the main world. */
    public record Due(SkyEvent event, double start, double end, Optional<SkyEvent> coveredBy) {}
}
