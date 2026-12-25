package net.ofatech.multiversaltale.domain.ports.place;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalDouble;

/** The time in each world. May be used from any thread. */
public interface WorldClocks {

    /** Empty while there is no main world. */
    Optional<LocalDateTime> mainTime();

    /** Real seconds of one day in the main world. */
    double mainDaySeconds();

    /** Seconds on the main world's clock in one real second, right now. 0 while its time is stopped. */
    double mainSpeed();

    /** Empty if this world is not open. */
    Optional<LocalDateTime> time(String world);

    /** The direction to the sun, up being positive y; empty while the world is not open. */
    Optional<net.ofatech.multiversaltale.domain.model.place.Vec> toSun(String world);

    /** @param seconds real seconds of one day, half of it light; empty for Hytale's own day */
    void setDay(String world, OptionalDouble seconds);

    void setTime(String world, LocalDateTime time);

    void setStopped(String world, boolean stopped);
}
