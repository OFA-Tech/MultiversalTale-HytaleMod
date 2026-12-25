package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.ofatech.multiversaltale.api.SeasonCalendar;
import net.ofatech.multiversaltale.domain.ports.game.WrittenCalendar;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreWrittenCalendarLockTest {

    @Test
    void noLockOfOursIsHeldWhileAnotherModsCalendarIsAsked() {
        AtomicReference<WrittenCalendar> calendar = new AtomicReference<>();
        AtomicBoolean asked = new AtomicBoolean();
        AtomicBoolean cameBack = new AtomicBoolean();
        SeasonCalendar other = () -> {
            if (asked.compareAndSet(false, true)) {
                Thread second = new Thread(() -> calendar.get().seasons());
                second.start();
                try {
                    second.join(2000);
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
                cameBack.set(!second.isAlive());
            }
            return List.of();
        };
        calendar.set(new ControlCoreWrittenCalendar(
                new ControlCoreDangerSourcesTest.Offers(List.of(other)), new RecordingLog()));

        calendar.get().seasons();

        assertThat(cameBack).isTrue();
    }
}
