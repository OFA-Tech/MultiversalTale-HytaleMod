package net.ofatech.multiversaltale.application.component;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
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
        }
    }
}
