package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.ofatech.multiversaltale.api.ProgressSource;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreProgressSourcesTest {

    private static final PlayerId PLAYER = new PlayerId(UUID.randomUUID());

    private final RecordingLog log = new RecordingLog();
    private final List<ProgressSource> offered = new ArrayList<>();
    private final ControlCoreProgressSources sources =
            new ControlCoreProgressSources(new ControlCoreDangerSourcesTest.Offers(offered), log, () -> this.nanos);
    private long nanos;

    @Test
    void oneYesIsEnoughAndNobodyKnowingIsNoAnswer() {
        assertThat(ask()).isEmpty();
        offered.add(new Source(null, Duration.ZERO));
        assertThat(ask()).isEmpty();
        offered.add(new Source(false, Duration.ZERO));
        assertThat(ask()).contains(false);
        offered.add(new Source(true, Duration.ZERO));
        assertThat(ask()).contains(true);
    }

    @Test
    void aSlowSourceIsNotAskedAfterFiveCallsUntilItIsAddedAgain() {
        Source slow = new Source(true, Duration.ofMillis(11));
        offered.add(slow);
        offered.add(new Source(false, Duration.ofMillis(10)));

        for (int i = 0; i < 5; i++) {
            assertThat(ask()).contains(true);
        }
        nanos += Duration.ofHours(1).toNanos();

        assertThat(ask()).contains(false);
        assertThat(slow.asked).isEqualTo(5);
        assertThat(log.lines).filteredOn(line -> line.startsWith("WARN")).hasSize(1);

        offered.set(0, new Source(true, Duration.ZERO));
        assertThat(ask()).contains(true);
    }

    @Test
    void aSourceSlowForOneNameIsSwitchedOffThoughItIsQuickForAnother() {
        Source source = new Source(true, Duration.ofMillis(11));
        source.slowFor = "boss";
        offered.add(source);

        for (int i = 0; i < 5; i++) {
            ask();
            sources.reached("quick", PLAYER);
        }

        assertThat(sources.reached("quick", PLAYER)).isEmpty();
        assertThat(source.asked).isEqualTo(9);
    }

    @Test
    void oneQuickAnswerStartsTheCountAgain() {
        Source source = new Source(true, Duration.ofMillis(11));
        offered.add(source);
        for (int i = 0; i < 4; i++) {
            ask();
        }
        source.takes = Duration.ZERO;
        ask();
        source.takes = Duration.ofMillis(11);
        for (int i = 0; i < 4; i++) {
            ask();
        }

        assertThat(ask()).contains(true);
    }

    @Test
    void aThrowingOrBrokenSourceCostsOnlyItsAnswerAndIsSwitchedOff() {
        int[] asked = {0, 0};
        offered.add((player, name) -> {
            asked[0]++;
            throw new IllegalStateException("no");
        });
        offered.add((player, name) -> {
            asked[1]++;
            throw new AssertionError("broken mod");
        });
        offered.add(new Source(false, Duration.ZERO));

        for (int i = 0; i < 8; i++) {
            assertThat(ask()).contains(false);
        }

        assertThat(asked).containsExactly(5, 5);
    }

    @Test
    void noLockOfOursIsHeldWhileASourceRuns() {
        offered.add((player, name) -> {
            if (name.equals("outer")) {
                return Optional.of(CompletableFuture.supplyAsync(
                                () -> sources.reached("inner", player).isPresent())
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join());
            }
            return Optional.of(true);
        });

        assertThat(sources.reached("outer", PLAYER)).contains(true);
    }

    private Optional<Boolean> ask() {
        return sources.reached("boss", PLAYER);
    }

    private final class Source implements ProgressSource {

        private final Boolean answer;
        private Duration takes;
        private int asked;
        private String slowFor;

        Source(Boolean answer, Duration takes) {
            this.answer = answer;
            this.takes = takes;
        }

        @Override
        public Optional<Boolean> reached(PlayerId player, String name) {
            asked++;
            nanos += slowFor == null || slowFor.equals(name) ? takes.toNanos() : 0;
            return Optional.ofNullable(answer);
        }
    }
}
