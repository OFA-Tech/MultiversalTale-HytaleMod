package net.ofatech.multiversaltale.application.component;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FailuresTest {

    private final Failures failures = new Failures();

    @Test
    void runningOutOfMemoryIsAlwaysNews() {
        OutOfMemoryError error = new OutOfMemoryError("heap");

        assertThat(failures.news("a", error)).isTrue();
        assertThat(failures.news("a", error)).isTrue();
    }
}
