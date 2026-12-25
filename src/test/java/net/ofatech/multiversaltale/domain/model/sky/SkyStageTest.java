package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class SkyStageTest {

    private static final String EARTH = SkyEvent.MAIN_WORLD;
    private static final SkyModel MODEL = new SkyModel(
            new SkyRules(Month.FIVE, false, OptionalInt.empty(), EclipseRate.OFTEN),
            Optional.of(new EclipseLimits(5.145, 1.474, 0.946, 0.428, 0.267, 0.259)));

    /** A night runs from .8 of a day to .2 of the next. */
    private static final SkyEvent NIGHT =
            SkyEvent.builder("test:night", "night", SkyMoment.NIGHT).build();

    private static final SkyEvent LOUD =
            SkyEvent.builder("test:loud", "loud", SkyMoment.NEVER).minutes(600).build();

    private static final SkyEvent SHORT =
            SkyEvent.builder("test:short", "short", SkyMoment.NEVER).minutes(72).build();

    private final SkyStage stage = new SkyStage();
    private SkyAgenda agenda = agenda(NIGHT, LOUD, SHORT);

    private static SkyAgenda agenda(SkyEvent... events) {
        return new SkyAgenda(MODEL, Arrays.asList(events), 7);
    }

    /** What changed, as "-id REASON" and "+id". */
    private List<String> turn(double day) {
        return stage.turn(agenda, EARTH, day)
                .map(change -> java.util.stream.Stream.concat(
                                change.ended().stream()
                                        .map(end -> "-" + end.shown().event().id() + " " + end.why()),
                                change.started().stream()
                                        .map(shown -> "+" + shown.event().id()))
                        .toList())
                .orElse(List.of());
    }

    @Test
    void anEventStartsOnceAndEndsWhenItsTimeIsOver() {
        assertThat(turn(2.5)).isEmpty();
        assertThat(turn(2.8)).containsExactly("+test:night");
        assertThat(turn(3.0)).isEmpty();
        assertThat(stage.shown())
                .hasValueSatisfying(shown -> assertThat(shown.byHand()).isFalse());
        assertThat(turn(3.2)).containsExactly("-test:night OVER");
        assertThat(stage.shown()).isEmpty();
    }

    @Test
    void oneStartedByHandReplacesTheNaturalOneWhichGoesOnAfterwards() {
        turn(2.9);
        stage.start(agenda, SHORT, 2.9);

        assertThat(turn(2.9)).containsExactly("-test:night REPLACED", "+test:short");
        assertThat(stage.shown()).hasValueSatisfying(shown -> {
            assertThat(shown.byHand()).isTrue();
            assertThat(shown.occurrence().end()).isCloseTo(2.95, within(1e-9));
        });
        assertThat(turn(2.95)).containsExactly("-test:short OVER", "+test:night");
    }

    @Test
    void oneStartedAMomentAgoCanBeStoppedBeforeTheSkyHasTurned() {
        turn(2.9);
        stage.start(agenda, SHORT, 2.9);

        assertThat(stage.stop()).isTrue();
        assertThat(turn(2.9)).isEmpty();
        assertThat(stage.shown())
                .hasValueSatisfying(shown -> assertThat(shown.event()).isEqualTo(NIGHT));
    }

    @Test
    void theLatestByHandWins() {
        stage.start(agenda, SHORT, 2.5);
        stage.start(agenda, LOUD, 2.51);

        assertThat(turn(2.51)).containsExactly("+test:loud");
        assertThat(turn(2.51)).isEmpty();
    }

    @Test
    void withoutMinutesAStartedOneLastsAsLongAsANight() {
        SkyEvent never = SkyEvent.builder("test:never", "never", SkyMoment.NIGHT)
                .chance(0)
                .build();
        agenda = agenda(never);
        stage.start(agenda, never, 2.3);
        turn(2.3);

        assertThat(stage.shown().orElseThrow().occurrence().end()).isCloseTo(2.7, within(1e-9));
    }

    @Test
    void aStartedEclipseLastsAsLongAsANaturalOne() {
        SkyEvent sun = SkyEvent.builder("test:sun", "sun", SkyMoment.SOLAR_ECLIPSE)
                .chance(0)
                .build();
        Eclipse natural = MODEL.nextEclipse(EclipseKind.SOLAR, 2.3).orElseThrow();
        agenda = agenda(sun);

        stage.start(agenda, sun, 2.3);
        turn(2.3);

        assertThat(stage.shown().orElseThrow().occurrence().end())
                .isCloseTo(2.3 + natural.end() - natural.start(), within(1e-9));
    }

    @Test
    void stoppingEndsWhatRunsAndItDoesNotComeBack() {
        turn(2.9);

        assertThat(stage.stop()).isTrue();

        assertThat(turn(2.91)).containsExactly("-test:night STOPPED");
        assertThat(turn(3.0)).isEmpty();
        assertThat(turn(3.8)).containsExactly("+test:night");
    }

    @Test
    void stoppingEndsOneStartedByHandToo() {
        stage.start(agenda, LOUD, 2.3);
        turn(2.3);

        stage.stop();

        assertThat(turn(2.31)).containsExactly("-test:loud STOPPED");
        assertThat(turn(2.32)).isEmpty();
    }

    @Test
    void aQuietDayChangesNothing() {
        assertThat(stage.turn(agenda, EARTH, 2.5)).isEmpty();
    }

    @Test
    void thereIsNothingToStopOnAQuietDay() {
        turn(2.5);

        assertThat(stage.stop()).isFalse();
    }

    @Test
    void anEventThatIsTakenOutOfTheListEndsAsStopped() {
        stage.start(agenda, LOUD, 2.9);
        turn(2.9);
        agenda = agenda(NIGHT);

        assertThat(turn(2.91)).containsExactly("-test:loud STOPPED", "+test:night");
    }

    @Test
    void timeSetBackEndsOneStartedByHandForGood() {
        stage.start(agenda, LOUD, 2.3);
        turn(2.3);

        assertThat(turn(1.5)).containsExactly("-test:loud OVER");
        assertThat(turn(2.3)).isEmpty();
    }

    @Test
    void aStopIsForgottenOnceTheEventsTimeIsOver() {
        agenda = agenda(NIGHT);
        turn(3.0);
        stage.stop();
        turn(3.01);
        turn(4.5);

        assertThat(turn(3.05)).hasSize(1);
    }
}
