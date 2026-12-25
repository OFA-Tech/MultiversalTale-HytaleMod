package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class TimedTest {

    private long now;
    private int asked;
    private final Timed<String> timed = new Timed<>("source", new RecordingLog(), () -> now);

    @Test
    void anErrorIsNoAnswerAndAfterFiveInARowTheSourceIsNotAskedAgain() {
        for (int n = 0; n < 8; n++) {
            assertThat(timed.<String>ask("broken", "a", source -> {
                        asked++;
                        throw new NoClassDefFoundError();
                    }))
                    .isNull();
        }

        assertThat(asked).isEqualTo(5);
        assertThat(timed.<String>ask("broken", "b", source -> "yes")).isNull();
        assertThat(timed.<String>ask("another", "a", source -> "yes")).isEqualTo("yes");
    }

    @Test
    void fiveSlowAnswersInARowSwitchTheSourceOff() {
        for (int n = 0; n < 5; n++) {
            assertThat(timed.<String>ask("slow", "a", source -> {
                        now += Duration.ofMillis(11).toNanos();
                        return "late";
                    }))
                    .isEqualTo("late");
        }

        assertThat(timed.<String>ask("slow", "a", source -> "yes")).isNull();
    }
}
