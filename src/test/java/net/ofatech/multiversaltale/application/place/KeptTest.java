package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.fakes.FakePlayerKeep;
import org.junit.jupiter.api.Test;

class KeptTest {

    private final PlayerId player = PlayerId.of(UUID.randomUUID());
    private final FakePlayerKeep store = new FakePlayerKeep();
    private long nanos;
    private final Kept<String> kept = new Kept<>(
            "test",
            "",
            value -> value.isEmpty() ? Map.of() : Map.of(value, 1.0),
            found -> found.isEmpty() ? "" : found.keySet().iterator().next(),
            () -> nanos);

    @Test
    void aChangeReachesTheDiskWithinHalfAMinute() {
        kept.store(store);

        kept.put(player, "a");
        kept.flush(player);
        assertThat(store.flushes).isZero();

        nanos += Duration.ofSeconds(30).toNanos();
        kept.flush(player);
        kept.flush(player);

        assertThat(store.flushes).isEqualTo(1);
    }

    @Test
    void nothingChangedMeansNothingIsWrittenToDisk() {
        kept.store(store);
        kept.put(player, "");
        nanos += Duration.ofHours(1).toNanos();

        kept.flush(player);
        kept.flushNow(player);

        assertThat(store.flushes).isZero();
    }

    @Test
    void leavingWritesAtOnce() {
        kept.store(store);
        kept.put(player, "a");

        kept.flushNow(player);

        assertThat(store.flushes).isEqualTo(1);
    }
}
