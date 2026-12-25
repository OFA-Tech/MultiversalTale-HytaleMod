package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.api.DangerRating;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreDangerRatingsTest {

    private static final PlayerId PLAYER = new PlayerId(UUID.randomUUID());

    private final RecordingLog log = new RecordingLog();
    private final List<DangerRating> offered = new ArrayList<>();
    private final ControlCoreDangerRatings ratings =
            new ControlCoreDangerRatings(new ControlCoreDangerSourcesTest.Offers(offered), log, () -> this.nanos);
    private long nanos;

    @Test
    void theFirstWithSomethingToSayCountsAndOtherwiseItIsNormal() {
        assertThat(rating()).isEqualTo(Rating.NORMAL);
        offered.add(new Source(null));
        assertThat(rating()).isEqualTo(Rating.NORMAL);
        offered.add(new Source(Rating.WEAK));
        offered.add(new Source(Rating.IMMUNE));
        assertThat(rating()).isEqualTo(Rating.WEAK);
    }

    @Test
    void onlyTheOneWhoRatedStrongerIsToldOfTheExposure() {
        Source quiet = new Source(null);
        Source stronger = new Source(Rating.STRONGER);
        Source later = new Source(Rating.STRONGER);
        offered.addAll(List.of(quiet, stronger, later));

        rating();
        ratings.exposed(PLAYER, "x:y", 0.5);

        assertThat(stronger.told).containsExactly(0.5);
        assertThat(quiet.told).isEmpty();
        assertThat(later.told).isEmpty();
    }

    @Test
    void aBrokenOrSlowSourceLeavesTheRatingNormalAndIsNotAskedForEver() {
        Source slow = new Source(Rating.IMMUNE);
        slow.takes = Duration.ofMillis(11);
        offered.add(slow);
        for (int i = 0; i < 5; i++) {
            rating();
        }
        assertThat(rating()).isEqualTo(Rating.NORMAL);
        assertThat(slow.asked).isEqualTo(5);

        offered.set(0, (player, danger) -> {
            throw new NoClassDefFoundError("gone");
        });
        assertThat(rating()).isEqualTo(Rating.NORMAL);
        assertThat(log.lines).anyMatch(line -> line.startsWith("ERROR"));
    }

    @Test
    void aSourceThatAnswersNonsenseIsPassedOverAndNotAskedForEver() {
        int[] asked = {0};
        offered.add((player, danger) -> {
            asked[0]++;
            return null;
        });
        offered.add(new Source(Rating.WEAK));

        for (int i = 0; i < 7; i++) {
            assertThat(rating()).isEqualTo(Rating.WEAK);
        }
        assertThat(asked[0]).isEqualTo(5);
    }

    @Test
    void aFirstSourceThatIsOffThrowsOrSaysNothingLeavesTheNextToAnswer() {
        offered.add((player, danger) -> java.util.Optional.empty());
        offered.add((player, danger) -> {
            throw new IllegalStateException("broken");
        });
        offered.add((player, danger) -> null);
        offered.add(new Source(Rating.WEAK));

        // The last rounds find the broken ones switched off.
        for (int i = 0; i < 8; i++) {
            assertThat(rating()).isEqualTo(Rating.WEAK);
        }
    }

    @Test
    void anExposedThatIsSlowEveryTimeIsSwitchedOffAndTheRatingGoesOn() {
        Source slow = new Source(Rating.STRONGER);
        slow.tellingTakes = Duration.ofMillis(11);
        offered.add(slow);

        for (int i = 0; i < 8; i++) {
            assertThat(rating()).isEqualTo(Rating.STRONGER);
            ratings.exposed(PLAYER, "x:y", 0.5);
        }

        assertThat(slow.told).hasSize(5);
    }

    @Test
    void anExposedThatThrowsTellsNobodyElseAndIsSwitchedOff() {
        Source broken = new Source(Rating.STRONGER);
        broken.tellingThrows = new IllegalStateException("broken");
        Source later = new Source(Rating.STRONGER);
        offered.addAll(List.of(broken, later));

        for (int i = 0; i < 8; i++) {
            assertThat(rating()).isEqualTo(Rating.STRONGER);
            ratings.exposed(PLAYER, "x:y", 0.5);
        }

        assertThat(broken.told).hasSize(5);
        assertThat(later.told).isEmpty();
        assertThat(later.asked).isZero();
        assertThat(log.lines).anyMatch(line -> line.startsWith("ERROR"));
    }

    @Test
    void theOneToldIsTheOneWhoRatedAlsoWhenItWouldNotAnswerAgain() {
        Source first = new Source(Rating.STRONGER);
        Source later = new Source(Rating.STRONGER);
        offered.addAll(List.of(first, later));
        rating();
        first.answer = null;

        ratings.exposed(PLAYER, "x:y", 0.5);

        assertThat(first.told).containsExactly(0.5);
        assertThat(later.told).isEmpty();
    }

    @Test
    void aSourceSlowForOneDangerIsSwitchedOffThoughItIsQuickForAnother() {
        Source source = new Source(Rating.WEAK);
        source.takes = Duration.ofMillis(11);
        source.slowFor = "x:y";
        offered.add(source);

        for (int i = 0; i < 5; i++) {
            rating();
            ratings.rating(PLAYER, "x:quick");
        }

        assertThat(rating()).isEqualTo(Rating.NORMAL);
        assertThat(ratings.rating(PLAYER, "x:quick")).isEqualTo(Rating.NORMAL);
    }

    private Rating rating() {
        return ratings.rating(PLAYER, "x:y");
    }

    private final class Source implements DangerRating {

        private Rating answer;
        private Duration tellingTakes = Duration.ZERO;
        private String slowFor;
        private RuntimeException tellingThrows;
        private final List<Double> told = new ArrayList<>();
        private Duration takes = Duration.ZERO;
        private int asked;

        private Source(Rating answer) {
            this.answer = answer;
        }

        @Override
        public Optional<Rating> rating(PlayerId player, String danger) {
            asked++;
            nanos += slowFor == null || slowFor.equals(danger) ? takes.toNanos() : 0;
            return Optional.ofNullable(answer);
        }

        @Override
        public void exposed(PlayerId player, String danger, double strength) {
            told.add(strength);
            nanos += tellingTakes.toNanos();
            if (tellingThrows != null) {
                throw tellingThrows;
            }
        }
    }
}
