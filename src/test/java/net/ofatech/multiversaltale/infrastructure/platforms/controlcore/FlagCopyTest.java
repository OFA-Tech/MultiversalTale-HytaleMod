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
    void itIsReadAgainAfterASecondOnceAndTheLastAnswerStandsMeanwhile() {
        ask();
        run();
        has = name -> false;
        pass(Duration.ofMillis(999));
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
    void aReadThatNeverComesBackStopsCountingAfterTenSeconds() {
        ask();
        run();
        pass(Duration.ofSeconds(1));
        ask();
        pass(Duration.ofMillis(9_999));
        assertThat(ask()).contains(true);

        pass(Duration.ofMillis(1));

        assertThat(ask()).isEmpty();
        assertThat(aside).hasSize(1);
    }

    @Test
    void anOlderOrGoneHelixCoreGivesNoAnswerAndIsLoggedOnce() {
        ask();
        run();
        has = name -> {
            throw new NoSuchMethodError("flags");
        };
        for (int i = 0; i < 3; i++) {
            pass(Duration.ofSeconds(1));
            ask();
            run();
            assertThat(ask()).isEmpty();
        }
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
