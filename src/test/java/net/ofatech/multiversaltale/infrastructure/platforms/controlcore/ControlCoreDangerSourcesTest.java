package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.controlcore.api.Answers;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkStatus;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.multiversaltale.api.DangerSource;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreDangerSourcesTest {

    private static final net.ofatech.multiversaltale.domain.model.PlayerId PLAYER =
            new net.ofatech.multiversaltale.domain.model.PlayerId(java.util.UUID.randomUUID());
    private static final Spot SPOT = new Spot("moon", 0, 0, 0);

    private final RecordingLog log = new RecordingLog();
    private final List<DangerSource> offered = new ArrayList<>();
    private final ControlCoreDangerSources sources =
            new ControlCoreDangerSources(new Offers(offered), log, () -> this.nanos);
    private long nanos;

    @Test
    void aSourceThatIsSlowFiveTimesInARowIsNotAskedAnyMoreAndTheOthersAre() {
        Source slow = new Source(Duration.ofMillis(11));
        Source quick = new Source(Duration.ofMillis(1));
        offered.add(slow);
        offered.add(quick);

        for (int i = 0; i < 4; i++) {
            assertThat(ask()).containsExactly(0.5, 0.5);
        }
        ask();

        assertThat(ask()).containsExactly(0.5);
        assertThat(slow.asked).isEqualTo(5);
        assertThat(log.lines)
                .filteredOn(line -> line.startsWith("WARN"))
                .singleElement()
                .asString()
                .contains(Source.class.getName());
    }

    @Test
    void oneQuickAnswerStartsTheCountAgainAndTenMillisecondsAreNotSlow() {
        Source source = new Source(Duration.ofMillis(11));
        offered.add(source);
        for (int i = 0; i < 4; i++) {
            ask();
        }
        source.takes = Duration.ofMillis(10);
        ask();
        source.takes = Duration.ofMillis(11);
        for (int i = 0; i < 4; i++) {
            ask();
        }

        assertThat(ask()).containsExactly(0.5);
    }

    @Test
    void aSourceThatThrowsFiveTimesInARowIsNotAskedAnyMore() {
        Source broken = new Source(Duration.ZERO);
        broken.fails = true;
        offered.add(broken);

        for (int i = 0; i < 8; i++) {
            assertThat(ask()).isEmpty();
        }

        assertThat(broken.asked).isEqualTo(5);
        assertThat(log.lines).filteredOn(line -> line.startsWith("WARN")).hasSize(1);
    }

    @Test
    void aSourceThatIsAddedAgainIsAskedAgain() {
        offered.add(new Source(Duration.ofMillis(11)));
        for (int i = 0; i < 5; i++) {
            ask();
        }
        assertThat(ask()).isEmpty();

        offered.set(0, new Source(Duration.ZERO));

        assertThat(ask()).containsExactly(0.5);
    }

    @Test
    void aSourceThatWasSwitchedOffIsAskedAgainAfterAMinute() {
        Source source = new Source(Duration.ofMillis(11));
        offered.add(source);
        for (int i = 0; i < 5; i++) {
            ask();
        }
        nanos += Duration.ofSeconds(59).toNanos();
        ask();
        assertThat(source.asked).isEqualTo(5);

        nanos += Duration.ofSeconds(1).toNanos();
        ask();
        ask();
        assertThat(source.asked).as("slow again at once").isEqualTo(6);

        nanos += Duration.ofMinutes(1).toNanos();
        source.takes = Duration.ZERO;
        assertThat(ask()).containsExactly(0.5);
        source.takes = Duration.ofMillis(11);
        for (int i = 0; i < 5; i++) {
            ask();
        }
        assertThat(source.asked).as("five strikes again").isEqualTo(12);
        assertThat(log.lines).filteredOn(line -> line.startsWith("WARN")).hasSize(1);
    }

    private List<Double> ask() {
        return sources.strengths("mymod:toxin", PLAYER, SPOT);
    }

    private final class Source implements DangerSource {

        private Duration takes;
        private boolean fails;
        private int asked;

        Source(Duration takes) {
            this.takes = takes;
        }

        @Override
        public double strength(String danger, net.ofatech.multiversaltale.domain.model.PlayerId player, Spot spot) {
            asked++;
            nanos += takes.toNanos();
            if (fails) {
                throw new IllegalStateException("no");
            }
            return 0.5;
        }
    }

    /** As ControlCore does it: a failing or silent one gives no answer. */
    record Offers(List<?> offered) implements LinksApi {

        @Override
        public LinksApi actingFor(PlayerId player) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Subscription register(Link link) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<LinkStatus> list() {
            return List.of();
        }

        @Override
        public <S, R> Optional<R> askFirst(Class<S> service, Function<? super S, ? extends R> question) {
            for (Object offer : offered) {
                try {
                    R answer = question.apply(service.cast(offer));
                    if (answer != null) {
                        return Optional.of(answer);
                    }
                } catch (RuntimeException e) {
                    // Passed over.
                }
            }
            return Optional.empty();
        }

        @Override
        public <S, R> Answers<R> askAll(Class<S> service, Function<? super S, ? extends R> question) {
            List<R> values = new ArrayList<>();
            for (Object offer : offered) {
                try {
                    R answer = question.apply(service.cast(offer));
                    if (answer != null) {
                        values.add(answer);
                    }
                } catch (RuntimeException e) {
                    continue;
                }
            }
            return new Answers<>(values, List.of());
        }
    }

    @Test
    void anErrorOfOneSourceCostsOnlyItsAnswer() {
        offered.add((danger, player, spot) -> {
            throw new AssertionError("broken mod");
        });
        offered.add(new Source(Duration.ZERO));

        assertThat(ask()).containsExactly(0.5);
        assertThat(ask()).containsExactly(0.5);
        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);
    }
}
