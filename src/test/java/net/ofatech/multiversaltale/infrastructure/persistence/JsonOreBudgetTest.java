package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonOreBudgetTest {

    private static final Instant NOON = Instant.parse("2026-12-25T12:00:00Z");

    private final RecordingLog log = new RecordingLog();

    @TempDir
    Path folder;

    private JsonOreBudget budget() {
        return new JsonOreBudget(folder, log);
    }

    @Test
    void oneCrashWithOreInAnHour() {
        JsonOreBudget ore = budget();

        assertThat(ore.take(NOON)).isTrue();
        assertThat(ore.take(NOON.plus(Duration.ofMinutes(59)))).isFalse();
        assertThat(ore.take(NOON.plus(Duration.ofHours(1)))).isTrue();
    }

    @Test
    void twelveInADayAndAgainTheNextDay() {
        JsonOreBudget ore = budget();
        for (int hour = 0; hour < 12; hour++) {
            assertThat(ore.take(NOON.minus(Duration.ofHours(12 - hour)))).isTrue();
        }

        assertThat(ore.take(NOON.plus(Duration.ofHours(2)))).isFalse();
        assertThat(ore.take(NOON.plus(Duration.ofHours(12)))).isTrue();
    }

    @Test
    void aRestartDoesNotResetTheCount() {
        budget().take(NOON);

        assertThat(budget().take(NOON.plus(Duration.ofMinutes(5)))).isFalse();
    }

    @Test
    void aClockSetBackGivesNoNewOre() {
        budget().take(NOON);

        assertThat(budget().take(NOON.minus(Duration.ofDays(3)))).isFalse();
    }

    @Test
    void anUnreadableCountMeansNoOreAndStaysAsItIs() throws IOException {
        Path file = folder.resolve("ore.json");
        Files.writeString(file, "{ broken");

        assertThat(budget().take(NOON)).isFalse();
        assertThat(file).hasContent("{ broken");
        assertThat(log.lines).isNotEmpty();
    }

    @Test
    void noOreWhenTheCountCannotBeSaved() throws IOException {
        Path notAFolder = Files.writeString(folder.resolve("file"), "x");

        assertThat(new JsonOreBudget(notAFolder, log).take(NOON)).isFalse();
    }
}
