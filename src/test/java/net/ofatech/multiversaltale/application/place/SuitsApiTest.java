package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.SuitKind;
import net.ofatech.multiversaltale.domain.model.danger.SuitKinds;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class SuitsApiTest {

    private final RecordingLog log = new RecordingLog();
    private final SuitKinds kinds = new SuitKinds(log);
    private final Suits suits = new Suits(kinds);

    @Test
    void aModAddsASuitThroughTheApiAndClosesIt() {
        Subscription handle = suits.register(
                "mymod",
                0,
                new SuitKind("mymod:suit", SuitKind.Slot.CHEST, Map.of(Danger.RADIATION.id(), 1.0), 100, true));

        assertThat(kinds.of("mymod:suit")).hasValueSatisfying(kind -> {
            assertThat(kind.item()).isEqualTo("mymod:suit");
            assertThat(kind.slot()).isEqualTo(SuitKind.Slot.CHEST);
            assertThat(kind.covers()).containsEntry(Danger.RADIATION.id(), 1.0);
            assertThat(kind.gas()).isEqualTo(100);
            assertThat(kind.thrusters()).isTrue();
        });

        handle.close();

        assertThat(kinds.of("mymod:suit")).isEmpty();
    }
}
