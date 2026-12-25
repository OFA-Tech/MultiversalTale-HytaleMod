package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ShippedTest {

    private final RecordingLog log = new RecordingLog();
    private final Shipped shipped = new Shipped(name -> !name.startsWith("Gone"), log);

    @Test
    void allThatIsThereShows() {
        assertThat(shipped.all("Mark", "Streak")).isTrue();
        assertThat(log.lines).isEmpty();
    }

    @Test
    void oneMissingParticleShowsNothingAndIsLoggedOnce() {
        assertThat(shipped.all("Mark", "Gone_Streak")).isFalse();
        assertThat(shipped.all("Mark", "Gone_Streak")).isFalse();

        assertThat(log.lines).singleElement().asString().contains("Gone_Streak");
    }
}
