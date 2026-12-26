package net.ofatech.multiversaltale.application.place;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;

/**
 * A value per player, in memory while the server runs. The store hears of changes only from {@link #write} and {@link
 * #save}, so a turn on a world's thread never writes.
 */
final class Kept<T> {

    private final String key;
    private final T none;
    private final Function<T, Map<String, Double>> encode;
    private final Function<Map<String, Double>, T> decode;
    private final Map<PlayerId, T> values = new ConcurrentHashMap<>();
    private final Set<PlayerId> changed = ConcurrentHashMap.newKeySet();
    private volatile PlayerKeep store;

    Kept(String key, T none, Function<T, Map<String, Double>> encode, Function<Map<String, Double>, T> decode) {
        this.key = key;
        this.none = none;
        this.encode = encode;
        this.decode = decode;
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

    /** The value, only if it is in memory already: nothing is read for it. */
    Optional<T> loaded(PlayerId player) {
        return Optional.ofNullable(values.get(player));
    }

    /** Everybody whose value is in memory: those here, and no one who left. */
    Set<PlayerId> known() {
        return Set.copyOf(values.keySet());
    }

    void put(PlayerId player, T value) {
        T before = get(player);
        values.put(player, value);
        if (!value.equals(before)) {
            changed.add(player);
        }
    }

    /** Hands a changed value to the store. Nothing goes to disk. */
    void write(PlayerId player) {
        PlayerKeep now = store;
        if (now != null && changed.remove(player)) {
            now.write(player, key, encode.apply(values.get(player)));
        }
    }

    /** Hands a change to the store and forgets the player here; the next {@link #get} asks the store again. */
    void leave(PlayerId player) {
        write(player);
        if (store != null) {
            values.remove(player);
        }
    }

    /** Everybody's changes, and one write to disk. Not for a world's thread. */
    void save() {
        PlayerKeep now = store;
        if (now != null) {
            changed.forEach(this::write);
            now.flush();
        }
    }
}
