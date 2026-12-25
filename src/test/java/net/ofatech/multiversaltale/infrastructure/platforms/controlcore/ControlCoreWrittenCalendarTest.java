package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.controlcore.api.Answers;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkStatus;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.multiversaltale.api.SeasonCalendar;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreWrittenCalendarTest {

    private static final List<CalendarSeason> FIRST = List.of(new CalendarSeason("First", 5));
    private static final List<CalendarSeason> SECOND = List.of(new CalendarSeason("Second", 5));

    private final RecordingLog log = new RecordingLog();
    private final List<SeasonCalendar> offered = new ArrayList<>();
    private final ControlCoreWrittenCalendar calendar = new ControlCoreWrittenCalendar(new Offers(offered), log);

    private static final class Calendar implements SeasonCalendar {

        private List<CalendarSeason> seasons;
        private boolean broken;

        private Calendar(List<CalendarSeason> seasons) {
            this.seasons = seasons;
        }

        @Override
        public List<CalendarSeason> seasons() {
            if (broken) {
                throw new IllegalStateException("broken");
            }
            return seasons;
        }
    }

    private static final class Other implements SeasonCalendar {

        @Override
        public List<CalendarSeason> seasons() {
            return SECOND;
        }
    }

    @Test
    void theFirstOfTwoAlwaysWinsAndOneWarningSaysSo() {
        offered.add(new Calendar(FIRST));
        offered.add(new Other());

        assertThat(calendar.seasons()).isEqualTo(FIRST);
        assertThat(calendar.seasons()).isEqualTo(FIRST);

        assertThat(log.lines).filteredOn(line -> line.startsWith("WARN")).hasSize(1);
    }

    @Test
    void theOtherDoesNotTakeOverWhileTheFirstFails() {
        Calendar first = new Calendar(FIRST);
        offered.add(first);
        offered.add(new Other());
        calendar.seasons();
        first.broken = true;

        assertThatThrownBy(calendar::seasons).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anErrorIsNotTheSameAsNoCalendar() {
        Calendar first = new Calendar(FIRST);
        offered.add(first);
        first.broken = true;

        assertThatThrownBy(calendar::seasons).isInstanceOf(IllegalStateException.class);
        first.broken = false;
        first.seasons = java.util.Arrays.asList((CalendarSeason) null);
        assertThatThrownBy(calendar::seasons).isInstanceOf(IllegalStateException.class);
        first.seasons = null;
        assertThatThrownBy(calendar::seasons).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aCalendarTakenAwayIsNone() {
        offered.add(new Calendar(FIRST));
        calendar.seasons();
        offered.clear();

        assertThat(calendar.seasons()).isEmpty();
    }

    @Test
    void anotherBrokenOneDoesNotStopTheFirst() {
        Calendar second = new Calendar(SECOND);
        second.broken = true;
        offered.add(new Other());
        offered.add(second);

        assertThat(calendar.seasons()).isEqualTo(SECOND);
    }

    @Test
    void anEmptyCalendarDoesNotWinOverOneWithSeasons() {
        offered.add(new Calendar(List.of()));
        offered.add(new Other());

        assertThat(calendar.seasons()).isEqualTo(SECOND);
    }

    /** Asks like ControlCore: one that fails is left out and named. */
    private record Offers(List<SeasonCalendar> offered) implements LinksApi {

        @Override
        public <S, R> Answers<R> askAll(Class<S> service, Function<? super S, ? extends R> question) {
            List<R> values = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            for (SeasonCalendar each : offered) {
                try {
                    values.add(question.apply(service.cast(each)));
                } catch (RuntimeException e) {
                    failed.add("mod:calendar");
                }
            }
            return new Answers<>(values, failed);
        }

        @Override
        public <S, R> Optional<R> askFirst(Class<S> service, Function<? super S, ? extends R> question) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Subscription register(Link link) {
            throw new UnsupportedOperationException();
        }

        @Override
        public LinksApi actingFor(net.ofatech.controlcore.domain.model.PlayerId player) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<LinkStatus> list() {
            throw new UnsupportedOperationException();
        }
    }
}
