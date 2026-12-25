package net.ofatech.multiversaltale.application.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import net.ofatech.multiversaltale.domain.event.DayStarted;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class DomainEventBusErrorTest {

    private final RecordingLog log = new RecordingLog();

    @Test
    void aListenerThrowingAnErrorDoesNotStopTheOthers() {
        DomainEventBus events = new DomainEventBus(log);
        List<String> said = new ArrayList<>();
        events.subscribe(DayStarted.class, e -> {
            throw new NoClassDefFoundError("old/Api");
        });
        events.subscribe(DayStarted.class, e -> said.add(e.world()));

        events.publish(new DayStarted("default"));

        assertThat(said).containsExactly("default");
        assertThat(log.contains("A listener of DayStarted failed")).isTrue();
    }

    @Test
    void repeatingWorkThrowingAnErrorCanRunAgain() {
        Runnable work = Safely.run(
                () -> {
                    throw new NoClassDefFoundError("old/Api");
                },
                log);

        work.run();
        work.run();

        assertThat(log.lines.stream().filter(line -> line.contains("A scheduled task failed")))
                .hasSize(2);
    }
}
