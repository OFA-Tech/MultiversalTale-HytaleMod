package net.ofatech.multiversaltale.domain.ports.place;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalDouble;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;

/** The time in each world. May be used from any thread. */
public interface WorldClocks {

    /** Empty while there is no main world. */
    Optional<LocalDateTime> mainTime();

    /** Real seconds of one day in the main world. */
    double mainDaySeconds();

    /** Seconds on the main world's clock in one real second, right now. 0 while its time is stopped. */
    double mainSpeed();

    /**
     * Whether the sun lights a world, and can burn, while its clock shows this. The one meaning of day for everything
     * that says day or night.
     * <p>
     * Empty when there is no time; then nobody can be told. In a floating place the sun is always in a direction: day
     * never ends there, whatever the clock shows.
     */
    default Optional<Boolean> sunUp(Optional<LocalDateTime> time, Optional<PlaceSheet> sheet) {
        if (time.isEmpty()) {
            return Optional.empty();
        }
        if (sheet.isPresent()) {
            Optional<FixedSky> sky = sheet.get().sky();
            if (sky.isPresent()) {
                return Optional.of(sky.get() == FixedSky.DAY);
            }
        }
        return Optional.of(sunUp(time.get()));
    }

    /**
     * Whether the sun lights a world while its clock shows this. The one meaning of day for everything that says day
     * or night.
     */
    boolean sunUp(LocalDateTime time);

    /** Empty if this world is not open. */
    Optional<LocalDateTime> time(String world);

    /** @param seconds real seconds of one day, half of it light; empty for Hytale's own day */
    void setDay(String world, OptionalDouble seconds);

    void setTime(String world, LocalDateTime time);

    void setStopped(String world, boolean stopped);
}
