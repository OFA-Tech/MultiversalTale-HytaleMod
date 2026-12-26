package net.ofatech.multiversaltale.fakes;

import java.util.HashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;

public final class FakePlayerKeep implements PlayerKeep {

    public final Map<String, Map<String, Double>> kept = new HashMap<>();
    public int writes;
    public int flushes;
    public boolean failing;

    @Override
    public Map<String, Double> read(PlayerId player, String key) {
        return kept.getOrDefault(player.value() + key, Map.of());
    }

    @Override
    public void write(PlayerId player, String key, Map<String, Double> numbers) {
        if (failing) {
            throw new IllegalStateException("cannot save");
        }
        writes++;
        if (numbers.isEmpty()) {
            kept.remove(player.value() + key);
        } else {
            kept.put(player.value() + key, Map.copyOf(numbers));
        }
    }

    @Override
    public void flush() {
        flushes++;
    }
}
