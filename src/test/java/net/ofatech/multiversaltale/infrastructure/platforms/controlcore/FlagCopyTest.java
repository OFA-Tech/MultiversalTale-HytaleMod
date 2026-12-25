package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class FlagCopyTest {

    private static final PlayerId PLAYER = new PlayerId(UUID.randomUUID());

    private final RecordingLog log = new RecordingLog();
    private final List<Runnable> aside = new ArrayList<>();
    private Predicate<String> has = name -> true;
    private int reads;
    private long nanos;
    private final FlagCopy copy = new FlagCopy(
            name -> {
                reads++;
                return has.test(name);
            },
            aside::add,
            () -> nanos,
            log);

    @Test
    void theAskingThreadNeverReadsTheFlagItself() {
        assertThat(ask()).isEmpty();
        assertThat(reads).isZero();

        run();

        assertThat(ask()).contains(true);
        assertThat(reads).isEqualTo(1);
    }

    @Test
    void itIsReadAgainAfterHalfASecondOnceAndTheLastAnswerStandsMeanwhile() {
        ask();
        run();
        has = name -> false;
        pass(Duration.ofMillis(499));
        ask();
        assertThat(aside).isEmpty();

        pass(Duration.ofMillis(1));
        assertThat(ask()).contains(true);
        assertThat(ask()).contains(true);
        assertThat(aside).hasSize(1);
        run();

        assertThat(ask()).contains(false);
    }

    @Test
    void aCopyReadMoreThanTwoSecondsAgoIsNoAnswer() {
        has = name -> false;
        ask();
        run();
        has = name -> true;
        pass(Duration.ofMinutes(5));

        assertThat(ask()).isEmpty();
        run();

        assertThat(ask()).contains(true);
    }

    @Test
    void aReadThatDoesNotComeBackKeepsTheLastAnswerForTwoSecondsOnly() {
        ask();
        run();
        pass(Duration.ofSeconds(1));
        ask();
        pass(Duration.ofSeconds(1));
        assertThat(ask()).contains(true);

        pass(Duration.ofMillis(1));

        assertThat(ask()).isEmpty();
        assertThat(aside).hasSize(1);
    }

    /** A turn comes about once a second, a little early or late, and the read ends a little after it. */
    @Test
    void somebodyWhoStaysAlwaysGetsAnAnswerAfterTheFirst() {
        ask();
        run();
        for (int turn : new int[] {999, 999, 1001, 999, 999, 1200, 900, 999, 999, 999}) {
            pass(Duration.ofMillis(turn));
            assertThat(ask()).contains(true);
            pass(Duration.ofMillis(20));
            run();
            pass(Duration.ofMillis(-20));
        }
    }

    @Test
    void aBrokenHelixCoreGivesNoAnswerAndIsLoggedOnce() {
        ask();
        run();
        has = name -> {
            throw new IllegalStateException("flags");
        };
        for (int i = 0; i < 3; i++) {
            pass(Duration.ofSeconds(1));
            ask();
            run();
            assertThat(ask()).isEmpty();
        }
        assertThat(reads).isEqualTo(4);
        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);
    }

    @Test
    void aHelixCoreThatDoesNotFitIsNotAskedAgain() {
        has = name -> {
            throw new NoSuchMethodError("flags");
        };
        for (int i = 0; i < 3; i++) {
            ask();
            run();
            pass(Duration.ofSeconds(1));
            assertThat(ask()).isEmpty();
            run();
        }
        assertThat(reads).isEqualTo(1);
        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);
    }

    @Test
    void aStoppedThreadIsNoAnswerAndNoError() {
        FlagCopy stopped = new FlagCopy(
                has,
                work -> {
                    throw new RejectedExecutionException();
                },
                () -> nanos,
                log);

        assertThat(stopped.reached(PLAYER, "boss")).isEmpty();
    }

    @Test
    void onceTheLinkHasStoppedAFreshCopyIsNoAnswerEither() {
        var thread = java.util.concurrent.Executors.newSingleThreadExecutor();
        FlagCopy stopping = new FlagCopy(has, thread, () -> nanos, log);
        stopping.reached(PLAYER, "boss");
        stopping.stop();
        thread.close();
        assertThat(stopping.reached(PLAYER, "boss")).isEmpty();
    }

    private Optional<Boolean> ask() {
        return copy.reached(PLAYER, "boss");
    }

    private void run() {
        List<Runnable> now = List.copyOf(aside);
        aside.clear();
        now.forEach(Runnable::run);
    }

    private void pass(Duration time) {
        nanos += time.toNanos();
    }
}
