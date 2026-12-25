package net.ofatech.multiversaltale.application.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.event.GhostEntering;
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

    private boolean ghostCancelled() {
        return bus.cancelledNow(
                GhostEntering.class, () -> new GhostEntering(PlayerId.of(UUID.randomUUID())), GhostEntering::cancelled);
    }

    @Test
    void anEventAskedAtOnceIsCancelledByAnyListenerOnTheCallingThread() {
        assertThat(ghostCancelled()).isFalse();
        var threads = new ArrayList<Thread>();
        bus.subscribe(GhostEntering.class, event -> threads.add(Thread.currentThread()));
        assertThat(ghostCancelled()).isFalse();

        bus.subscribe(GhostEntering.class, GhostEntering::cancel);
        bus.subscribe(GhostEntering.class, event -> threads.add(Thread.currentThread()));

        assertThat(ghostCancelled()).isTrue();
        assertThat(threads).containsOnly(Thread.currentThread()).hasSize(3);
    }

    @Test
    void aListenerThatThrowsAtOnceCancelsNothingAndItsModIsNamedOnce() {
        bus.subscribe(GhostEntering.class, event -> {
            event.cancel();
            throw new IllegalStateException("first");
        });
        bus.subscribe(GhostEntering.class, event -> {
            throw new IllegalStateException("second");
        });

        assertThat(ghostCancelled()).isFalse();
        assertThat(ghostCancelled()).isFalse();
        assertThat(log.lines).filteredOn(line -> line.contains("GhostEntering")).hasSize(1);
    }
}
