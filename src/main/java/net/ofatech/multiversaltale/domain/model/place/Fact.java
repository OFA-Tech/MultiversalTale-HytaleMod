package net.ofatech.multiversaltale.domain.model.place;

import java.time.LocalDate;
import java.util.Optional;

/** One value of a place: either known, or unknown with the reason. Unknown is never zero. */
public sealed interface Fact<T> permits Fact.Known, Fact.Unknown {

    /**
     * @param note for a game rule, why we chose this value
     * @param source where the value comes from; empty for a game rule, and when this server's admin set it
     * @param gameRule our own choice, never shown as a measured value
     */
    record Known<T>(T value, String note, Optional<Source> source, boolean gameRule) implements Fact<T> {

        public Known(T value, String note, Optional<Source> source) {
            this(value, note, source, false);
        }
    }

    record Unknown<T>(String reason) implements Fact<T> {}

    record Source(String id, String url, LocalDate checked) {}
}
