package net.ofatech.multiversaltale.application.place;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.LongSupplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;

/** A value per player: in memory while the server runs, and in the store over a restart. */
final class Kept<T> {

    /** A crash loses at most this much. */
    private static final long FLUSH = Duration.ofSeconds(30).toNanos();

    private final String key;
    private final T none;
    private final Function<T, Map<String, Double>> encode;
    private final Function<Map<String, Double>, T> decode;
    private final LongSupplier nanos;
    private final Map<PlayerId, T> values = new ConcurrentHashMap<>();
    private final Set<PlayerId> unflushed = ConcurrentHashMap.newKeySet();
    private final Map<PlayerId, Long> flushed = new ConcurrentHashMap<>();
    private volatile PlayerKeep store;

    Kept(
            String key,
            T none,
            Function<T, Map<String, Double>> encode,
            Function<Map<String, Double>, T> decode,
            LongSupplier nanos) {
        this.key = key;
        this.none = none;
        this.encode = encode;
        this.decode = decode;
        this.nanos = nanos;
    }

    void store(PlayerKeep found) {
        store = found;
    }

    T get(PlayerId player) {
        T known = values.get(player);
        if (known != null) {
            return known;
        }
        PlayerKeep now = store;
        if (now == null) {
            return none;
        }
        T found = decode.apply(now.read(player, key));
        T first = values.putIfAbsent(player, found);
        return first == null ? found : first;
    }

    void put(PlayerId player, T value) {
        T before = get(player);
        values.put(player, value);
        PlayerKeep now = store;
        if (now != null && !value.equals(before)) {
            now.write(player, key, encode.apply(value));
            unflushed.add(player);
            flushed.putIfAbsent(player, nanos.getAsLong());
        }
    }

    /** Writes to disk when the last time is long enough ago. */
    void flush(PlayerId player) {
        Long last = flushed.get(player);
        if (last != null && nanos.getAsLong() - last >= FLUSH) {
            flushNow(player);
        }
    }

    void flushNow(PlayerId player) {
        PlayerKeep now = store;
        if (now != null && unflushed.remove(player)) {
            flushed.put(player, nanos.getAsLong());
            now.flush(player, key);
        }
    }
}
