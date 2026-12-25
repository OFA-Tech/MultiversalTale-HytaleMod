package net.ofatech.multiversaltale.application.component;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class FailuresTest {

    private long seconds;
    private final Failures failures = new Failures(() -> seconds * 1_000_000_000L);

    @Test
    void runningOutOfMemoryIsNewsOnceAMinuteForEachKindWhoeverHasIt() {
        OutOfMemoryError error = new OutOfMemoryError("heap");

        assertThat(failures.news("a", error)).isTrue();
        seconds = 59;
        assertThat(failures.news("a", error)).isFalse();
        assertThat(failures.news("b", error)).isFalse();
        assertThat(failures.news("b", new InternalError("x"))).isTrue();
        seconds = 60;
        assertThat(failures.news("b", error)).isTrue();
        assertThat(failures.news("a", error)).isFalse();
    }

    @Test
    void aFailureEveryOtherSecondIsWrittenOnceInFullAndThenALineAMinute() {
        RecordingLog log = new RecordingLog();
        for (seconds = 0; seconds <= 120; seconds++) {
            String what = "body " + UUID.nameUUIDFromBytes(new byte[] {(byte) (seconds / 2 % 4)});
            if (seconds % 2 == 0) {
                failures.report(log, what, "A turn failed", new IllegalStateException("boom"));
            } else {
                failures.worked(what);
            }
        }

        assertThat(log.lines)
                .containsExactly(
                        "ERROR A turn failed: java.lang.IllegalStateException: boom",
                        "WARN A turn failed: java.lang.IllegalStateException: boom",
                        "WARN A turn failed: java.lang.IllegalStateException: boom");
    }

    @Test
    void anotherKindOfErrorOrAnotherTaskDoesNotWaitForTheMinute() {
        assertThat(failures.news("a", new IllegalStateException("x"))).isTrue();
        assertThat(failures.news("a", new IllegalArgumentException("x"))).isTrue();
        assertThat(failures.news("b", new IllegalStateException("x"))).isTrue();
    }

    @Test
    void aNewMessageWithinTheMinuteIsWrittenAfterIt() {
        assertThat(failures.news("a", new IllegalStateException("one"))).isTrue();
        assertThat(failures.news("a", new IllegalStateException("two"))).isFalse();
        seconds = 60;
        assertThat(failures.news("a", new IllegalStateException("two"))).isTrue();
    }

    @Test
    void aMessageThatOnlyChangesItsNumbersIsNoNews() {
        assertThat(failures.news("a", new IllegalStateException("tick 41 of 7")))
                .isTrue();
        assertThat(failures.news("a", new IllegalStateException("tick 42 of 7")))
                .isFalse();
    }

    @Test
    void aStackOverflowIsNoNewsTheSecondTimeButABrokenMachineIs() {
        assertThat(failures.news("a", new StackOverflowError())).isTrue();
        assertThat(failures.news("a", new StackOverflowError())).isFalse();
        assertThat(failures.news("b", new InternalError("x"))).isTrue();
        seconds = 60;
        assertThat(failures.news("b", new InternalError("x"))).isTrue();
    }

    @Test
    void aMessageThatOnlyChangesAnObjectsHashIsNoNews() {
        assertThat(failures.news("a", new IllegalStateException("no world Foo@1b6d3586 here")))
                .isTrue();
        assertThat(failures.news("a", new IllegalStateException("no world Foo@cafeAbe here")))
                .isFalse();
    }

    @Test
    void anAtSignTakesNoLettersFromTheWordAfterIt() {
        for (String word : List.of("Badger", "Dadger", "Bad", "Dad")) {
            assertThat(failures.news("a", new IllegalStateException("no mail for x@" + word)))
                    .as(word)
                    .isTrue();
            seconds += 60;
        }
    }

    @Test
    void tenThousandDifferentFailuresAreNotAllKept() {
        RecordingLog log = new RecordingLog();
        for (int i = 0; i < 10_000; i++) {
            failures.report(log, "world " + name(i), "A turn failed", new IllegalStateException("no " + name(i)));
        }

        assertThat(failures.remembered()).isLessThanOrEqualTo(3000);
    }

    @Test
    void anOldFailureThatGoesOnIsNoNewsAmongManyOthers() {
        assertThat(failures.news("old", new IllegalStateException("boom"))).isTrue();
        for (int i = 0; i < 10_000; i++) {
            failures.news("world " + name(i), new IllegalStateException("x"));
            if (i % 100 == 0) {
                seconds += 60;
                assertThat(failures.news("old", new IllegalStateException("boom")))
                        .as("after %s others", i)
                        .isFalse();
            }
        }
    }

    /** Letters only: numbers make no difference between two messages. */
    private static String name(int number) {
        return Integer.toString(number)
                .chars()
                .mapToObj(digit -> "" + (char) (digit - '0' + 'a'))
                .reduce("", String::concat);
    }

    @Test
    void aBrokenMachineIsWrittenInFullOnceAndThenAsOneLineAMinute() {
        RecordingLog log = new RecordingLog();
        OutOfMemoryError error = new OutOfMemoryError("heap");

        failures.report(log, "a", "Failed", error);
        seconds = 60;
        failures.report(log, "b", "Failed", error);

        assertThat(log.lines).hasSize(2);
        assertThat(log.lines.get(0)).startsWith("ERROR ");
        assertThat(log.lines.get(1)).startsWith("WARN ").contains("java.lang.OutOfMemoryError: heap");
    }
}
