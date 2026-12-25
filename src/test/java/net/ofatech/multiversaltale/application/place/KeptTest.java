package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.fakes.FakePlayerKeep;
import org.junit.jupiter.api.Test;

class KeptTest {

    private final PlayerId player = PlayerId.of(UUID.randomUUID());
    private final PlayerId other = PlayerId.of(UUID.randomUUID());
    private final FakePlayerKeep store = new FakePlayerKeep();
    private final Kept<String> kept = new Kept<>(
            "test",
            "",
            value -> value.isEmpty() ? Map.of() : Map.of(value, 1.0),
            found -> found.isEmpty() ? "" : found.keySet().iterator().next());

    @Test
    void aChangeStaysInMemoryUntilItIsSaved() {
        kept.store(store);

        kept.put(player, "a");
        kept.put(player, "b");
        assertThat(store.writes).isZero();
        assertThat(store.flushes).isZero();

        kept.put(other, "c");
        kept.save();

        assertThat(store.writes).isEqualTo(2);
        assertThat(store.flushes).isEqualTo(1);
    }

    @Test
    void nothingChangedMeansNothingIsWritten() {
        kept.store(store);
        kept.put(player, "");

        kept.write(player);
        kept.save();

        assertThat(store.writes).isZero();
    }

    @Test
    void leavingHandsTheValueOverWithoutTheDisk() {
        kept.store(store);
        kept.put(player, "a");

        kept.write(player);

        assertThat(store.writes).isEqualTo(1);
        assertThat(store.flushes).isZero();
    }
}
