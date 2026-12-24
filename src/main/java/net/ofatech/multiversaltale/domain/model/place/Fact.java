package net.ofatech.multiversaltale.domain.model.place;

import java.time.LocalDate;
import java.util.Optional;

/** One value of a place: either known, or unknown with the reason. Unknown is never zero. */
public sealed interface Fact<T> permits Fact.Known, Fact.Unknown {

    /** @param source where the value comes from; empty when this server's admin set it */
    record Known<T>(T value, String note, Optional<Source> source) implements Fact<T> {}

    record Unknown<T>(String reason) implements Fact<T> {}

    record Source(String id, String url, LocalDate checked) {}
}
