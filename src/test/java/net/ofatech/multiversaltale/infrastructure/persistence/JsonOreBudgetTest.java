package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JsonOreBudgetTest {

    private static final Instant NOON = Instant.parse("2026-12-25T12:00:00Z");

    private final RecordingLog log = new RecordingLog();

    @TempDir
    Path folder;

    @Test
    void theCountCarriesItsVersionAndANewerOneIsLeftAlone() throws Exception {
        assertThat(budget().take(NOON)).isTrue();
        Path file = folder.resolve("ore.json");
        assertThat(Files.readString(file)).contains("\"version\":1");

        String newer = "{\"version\":2,\"last\":\"2000-01-01T00:00:00Z\",\"today\":0}";
        Files.writeString(file, newer);

        assertThat(budget().take(NOON)).isFalse();
        assertThat(file).hasContent(newer);
    }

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

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "[]",
                "{\"last\":\"2026-12-20T12:00:00Z\"}",
                "{\"last\":\"2026-12-20T12:00:00Z\",\"today\":\"many\"}",
                "{\"last\":\"2026-12-20T12:00:00Z\",\"today\":-500}",
                "{\"last\":\"soon\",\"today\":1}"
            })
    void aDamagedCountMeansNoOreAndStaysAsItIs(String damaged) throws IOException {
        Path file = Files.writeString(folder.resolve("ore.json"), damaged);

        assertThat(budget().take(NOON)).isFalse();
        assertThat(file).hasContent(damaged);
    }

    @Test
    void aClockSetForwardAndBackGivesNoOreUntilItHasCaughtUp() {
        JsonOreBudget ore = budget();
        ore.take(NOON);

        assertThat(ore.take(NOON.plus(Duration.ofDays(10)))).isTrue();
        assertThat(ore.take(NOON.plus(Duration.ofDays(1)))).isFalse();
        assertThat(ore.take(NOON.plus(Duration.ofDays(10)).plusSeconds(3600))).isTrue();
    }

    @Test
    void twoWorldsAtTheSameMomentGetOreOnce() throws IOException, InterruptedException {
        for (int round = 0; round < 20; round++) {
            Files.deleteIfExists(folder.resolve("ore.json"));
            JsonOreBudget ore = budget();
            AtomicInteger got = new AtomicInteger();
            List<Thread> worlds = Stream.generate(() -> new Thread(() -> {
                        if (ore.take(NOON)) {
                            got.incrementAndGet();
                        }
                    }))
                    .limit(4)
                    .toList();
            worlds.forEach(Thread::start);
            for (Thread world : worlds) {
                world.join();
            }

            assertThat(got).hasValue(1);
        }
    }

    @Test
    void noOreWhenTheCountCannotBeSaved() throws IOException {
        Path notAFolder = Files.writeString(folder.resolve("file"), "x");

        assertThat(new JsonOreBudget(notAFolder, log).take(NOON)).isFalse();
    }
}
