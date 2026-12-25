package net.ofatech.multiversaltale.application.event;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.multiversaltale.domain.event.PlaceEntering;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class DomainEventBusTest {

    private final RecordingLog log = new RecordingLog();
    private final DomainEventBus bus = new DomainEventBus(log);

    @Test
    void aListenerThatKeepsThrowingIsLoggedOnce() {
        bus.subscribe(PlaceEntering.class, event -> {
            throw new IllegalStateException("broken");
        });

        ask();
        ask();

        assertThat(log.lines).hasSize(1);
    }

    private void ask() {
        PlayerId player = new PlayerId(new java.util.UUID(1, 2));
        bus.ask(PlaceEntering.class, () -> new PlaceEntering(player, "test:moon"), PlaceEntering::cancelled)
                .join();
    }
}
