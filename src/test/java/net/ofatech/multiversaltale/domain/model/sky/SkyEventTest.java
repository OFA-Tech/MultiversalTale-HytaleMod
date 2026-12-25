package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class SkyEventTest {

    private static final int NIGHTS = 20_000;

    @Test
    void theBuilderFillsInTheUsualValues() {
        assertThat(SkyEvent.builder("test:moon", "Moon", SkyMoment.NIGHT).build())
                .isEqualTo(new SkyEvent(
                        "test:moon",
                        "Moon",
                        SkyMoment.NIGHT,
                        1,
                        Set.of(SkyEvent.MAIN_WORLD),
                        0,
                        Optional.empty(),
                        0,
                        true));
        assertThat(SkyEvent.builder("test:moon", "Moon", SkyMoment.NIGHT)
                        .chance(0.5)
                        .places("test:rock")
                        .minutes(30)
                        .weather("Red_Sky")
                        .rank(3)
                        .warn(false)
                        .build())
                .isEqualTo(new SkyEvent(
                        "test:moon",
                        "Moon",
                        SkyMoment.NIGHT,
                        0.5,
                        Set.of("test:rock"),
                        30,
                        Optional.of("Red_Sky"),
                        3,
                        false));
    }

    @Test
    void anEventLastsSevenDaysAtMost() {
        assertThat(event(SkyMoment.NIGHT, Set.of(SkyEvent.MAIN_WORLD), 10_080).minutes())
                .isEqualTo(10_080);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> event(SkyMoment.NIGHT, Set.of(SkyEvent.MAIN_WORLD), 10_081))
                .withMessageContaining("minutes");
    }

    @Test
    void theHigherRankWinsAndThenTheFirstIdInTheAlphabet() {
        SkyEvent high = ranked("z:high", 100);
        SkyEvent first = ranked("a:low", 0);
        SkyEvent second = ranked("b:low", 0);

        assertThat(Stream.of(second, first, high).sorted(SkyEvent.WINNER_FIRST)).containsExactly(high, first, second);
        assertThat(Stream.of(high, first, second).sorted(SkyEvent.WINNER_FIRST)).containsExactly(high, first, second);
    }

    @Test
    void ranksAtBothEndsAreComparedCorrectly() {
        SkyEvent lowest = ranked("a:lowest", Integer.MIN_VALUE);
        SkyEvent highest = ranked("b:highest", Integer.MAX_VALUE);

        assertThat(Stream.of(lowest, highest).sorted(SkyEvent.WINNER_FIRST)).containsExactly(highest, lowest);
    }

    @Test
    void theSameNightAlwaysGivesTheSameAnswer() {
        assertThat(nights(chance("test:blood_moon", 0.2), 7)).isEqualTo(nights(chance("test:blood_moon", 0.2), 7));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.05, 0.2, 0.5, 0.9})
    void itComesAsOftenAsItsChance(double chance) {
        for (long seed : new long[] {0, 1, -1, 123_456_789}) {
            assertThat(nights(chance("test:blood_moon", chance), seed).size() / (double) NIGHTS)
                    .isCloseTo(chance, within(0.015));
        }
    }

    @Test
    void zeroNeverComesAndOneAlwaysDoes() {
        assertThat(nights(chance("test:blood_moon", 0), 7)).isEmpty();
        assertThat(nights(chance("test:blood_moon", 1), 7)).hasSize(NIGHTS);
    }

    @Test
    void anotherWorldOrEventHasOtherNights() {
        List<Long> nights = nights(chance("test:blood_moon", 0.5), 7);

        assertThat(shared(nights, nights(chance("test:blood_moon", 0.5), 8))).isCloseTo(0.5, within(0.03));
        assertThat(shared(nights, nights(chance("test:blue_moon", 0.5), 7))).isCloseTo(0.5, within(0.03));
    }

    @Test
    void oneNightSaysNothingAboutTheNext() {
        List<Long> nights = nights(chance("test:blood_moon", 0.5), 7);

        assertThat(shared(nights, nights.stream().map(night -> night + 1).toList()))
                .isCloseTo(0.5, within(0.03));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN})
    void aChanceIsFromZeroToOne(double chance) {
        assertThatIllegalArgumentException().isThrownBy(() -> chance("test:blood_moon", chance));
    }

    @ParameterizedTest
    @EnumSource(
            value = SkyMoment.class,
            names = {"FULL_MOON", "NEW_MOON"})
    void phasesOfTheMoonWorkOnlyInTheMainWorld(SkyMoment when) {
        assertThat(event(when, Set.of(SkyEvent.MAIN_WORLD), 0).when()).isEqualTo(when);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> event(when, Set.of(SkyEvent.MAIN_WORLD, "test:rock"), 0))
                .withMessageContaining("test:rock");
    }

    @Test
    void otherPlacesCanSeeAnEclipseOrANight() {
        assertThat(event(SkyMoment.LUNAR_ECLIPSE, Set.of("test:rock"), 0).places())
                .containsExactly("test:rock");
        assertThat(event(SkyMoment.NIGHT, Set.of("test:rock"), 0).places()).containsExactly("test:rock");
    }

    @Test
    void anEventThatIsOnlyStartedByHandNeedsItsOwnLength() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> event(SkyMoment.NEVER, Set.of(SkyEvent.MAIN_WORLD), 0))
                .withMessageContaining("minutes");
        assertThat(event(SkyMoment.NEVER, Set.of(SkyEvent.MAIN_WORLD), 30).minutes())
                .isEqualTo(30);
    }

    @Test
    void wrongValuesAreRefused() {
        assertThatIllegalArgumentException().isThrownBy(() -> event(SkyMoment.NIGHT, Set.of(), 0));
        assertThatIllegalArgumentException().isThrownBy(() -> event(SkyMoment.NIGHT, Set.of("rock"), 0));
        assertThatIllegalArgumentException().isThrownBy(() -> event(SkyMoment.NIGHT, Set.of("test:rock"), -1));
        assertThatIllegalArgumentException().isThrownBy(() -> ranked("blood_moon", 0));
        assertThatIllegalArgumentException().isThrownBy(() -> named(" ", Optional.empty()));
        assertThatIllegalArgumentException().isThrownBy(() -> named("Blood moon", Optional.of(" ")));
    }

    @Test
    void laterChangesToThePlacesDoNotReachTheEvent() {
        Set<String> places = new HashSet<>(Set.of("test:rock"));
        SkyEvent event = event(SkyMoment.NIGHT, places, 0);
        places.clear();

        assertThat(event.places()).containsExactly("test:rock");
    }

    private static double shared(List<Long> some, List<Long> others) {
        Set<Long> known = new HashSet<>(others);
        return some.stream().filter(known::contains).count() / (double) some.size();
    }

    private static List<Long> nights(SkyEvent event, long seed) {
        return LongStream.range(0, NIGHTS)
                .filter(night -> event.comes(seed, night))
                .boxed()
                .toList();
    }

    private static SkyEvent chance(String id, double chance) {
        return new SkyEvent(
                id, "Moon", SkyMoment.FULL_MOON, chance, Set.of(SkyEvent.MAIN_WORLD), 0, Optional.empty(), 0, true);
    }

    private static SkyEvent ranked(String id, int rank) {
        return new SkyEvent(
                id, "Moon", SkyMoment.NIGHT, 1, Set.of(SkyEvent.MAIN_WORLD), 0, Optional.empty(), rank, true);
    }

    private static SkyEvent event(SkyMoment when, Set<String> places, int minutes) {
        return new SkyEvent("test:moon", "Moon", when, 1, places, minutes, Optional.empty(), 0, true);
    }

    private static SkyEvent named(String name, Optional<String> weather) {
        return new SkyEvent("test:moon", name, SkyMoment.NIGHT, 1, Set.of(SkyEvent.MAIN_WORLD), 0, weather, 0, true);
    }

    @Test
    void anEventWithoutAMomentIsRefused() {
        assertThatThrownBy(() ->
                        new SkyEvent("test:a", "a", null, 1, Set.of(SkyEvent.MAIN_WORLD), 1, Optional.empty(), 0, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("when");
        assertThatThrownBy(
                        () -> SkyEvent.builder("test:a", "a", null).minutes(1).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("when");
    }
}
