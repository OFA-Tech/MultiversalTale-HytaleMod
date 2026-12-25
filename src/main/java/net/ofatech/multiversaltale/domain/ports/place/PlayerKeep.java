package net.ofatech.multiversaltale.domain.ports.place;

import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Named numbers kept per player over a restart. */
public interface PlayerKeep {

    /** Empty when nothing is kept, or what is kept cannot be read; that is never written over. */
    Map<String, Double> read(PlayerId player, String key);

    /** Remembered at once, on disk after {@link #flush}. An empty map erases; NaN and infinity are never kept. */
    void write(PlayerId player, String key, Map<String, Double> numbers);

    /** Everything written so far, of everybody. Writes a file, so not for a world's thread. */
    void flush();
}
