package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class SkyAddedEventTest {

    private static final String EARTH = SkyEvent.MAIN_WORLD;

    private static final SkyModel MODEL = new SkyModel(
            new SkyRules(Month.FIVE, false, OptionalInt.empty(), EclipseRate.OFTEN),
            Optional.of(new EclipseLimits(1.474, 0.946, 0.428, 5.145, 0.267, 0.259)));

    private static SkyEvent.Builder night(String id) {
        return SkyEvent.builder(id, id, SkyMoment.NIGHT);
    }

    private static SkyAgenda agenda(SkyEvent... events) {
        // Spring for ten days, then autumn for ten.
        return new SkyAgenda(
                MODEL,
                List.of(events),
                7,
                (place, night) -> Optional.of(Math.floorMod(night, 20) < 10 ? "spring" : "autumn"));
    }

    private static List<Double> starts(SkyAgenda agenda, String id, int days) {
        List<Double> starts = new ArrayList<>();
        double day = 0;
        for (Optional<SkyAgenda.Occurrence> next = agenda.next(EARTH, id, day);
                next.isPresent() && next.get().start() < days;
                next = agenda.next(EARTH, id, day)) {
            day = next.get().start();
            starts.add(day);
        }
        return starts;
    }

    /** What a clock that ticks through the days sees begin. */
    private static List<Double> ticked(SkyAgenda agenda, String id, int days) {
        List<Double> starts = new ArrayList<>();
        // What runs already at the start did not begin there.
        boolean on = agenda.running(EARTH, 0.001).stream()
                .findFirst()
                .filter(one -> one.event().id().equals(id))
                .isPresent();
        for (int tick = 0; tick < days * 100; tick++) {
            double day = tick / 100.0 + 0.001;
            var shown = agenda.running(EARTH, day).stream().findFirst();
            boolean now = shown.filter(one -> one.event().id().equals(id)).isPresent();
            if (now && !on) {
                starts.add(day);
            }
            on = now;
        }
        return starts;
    }

    @Test
    void nightsAreNeverCloserThanAsked() {
        List<Double> starts = starts(agenda(night("test:a").atLeast(10).build()), "test:a", 2000);

        assertThat(starts.size()).isGreaterThan(150);
        for (int i = 1; i < starts.size(); i++) {
            // Also across the blocks of 640 nights.
            assertThat(starts.get(i) - starts.get(i - 1)).isBetween(9.99, 19.01);
        }
    }

    @Test
    void aHundredNightsApartIsTheMostAndLessThanNoneIsRefused() {
        assertThatCode(() -> night("test:a").atLeast(100).build()).doesNotThrowAnyException();
        assertThatThrownBy(() -> night("test:a").atLeast(-1).build()).hasMessageContaining("atLeast");
    }

    @Test
    void nightsAreCountedInBlocksOf6400() {
        SkyAgenda late = new SkyAgenda(
                MODEL,
                List.of(night("test:a").atLeast(100).seasons("spring").build()),
                7,
                (place, night) -> Optional.of(night < 50 ? "autumn" : "spring"));

        List<Long> nights = starts(late, "test:a", 6600).stream()
                .map(start -> Math.round(start + 0.2))
                .toList();

        // A block's last hundred never count, so the next one starts on its own first night.
        assertThat(nights).startsWith(50L, 150L).containsSubsequence(6150L, 6250L, 6400L, 6500L);
    }

    @Test
    void theMoonAndTheSeasonChooseTheNights() {
        SkyEvent event = night("test:a").moon(MoonPhase.FULL).seasons("spring").build();

        List<Double> starts = starts(agenda(event), "test:a", 400);

        assertThat(starts).isNotEmpty().allSatisfy(start -> {
            long midnight = Math.round(start + 0.2);
            assertThat(MODEL.drawnPhase(midnight)).isEqualTo(MoonPhase.FULL);
            assertThat(Math.floorMod(midnight, 20)).isLessThan(10);
        });
        SkyAgenda bare = new SkyAgenda(MODEL, List.of(event), 7);
        assertThat(bare.running(EARTH, starts.get(0) + 0.1)).isEmpty();
    }

    @Test
    void nextAndAClockAgreeWithAllTheRules() {
        SkyAgenda agenda = agenda(
                night("test:a")
                        .chance(0.6)
                        .atLeast(3)
                        .moon(MoonPhase.FULL, MoonPhase.NEW)
                        .build(),
                night("test:b").chance(0.3).seasons("spring").rank(5).build());

        for (String id : List.of("test:a", "test:b")) {
            List<Double> told = starts(agenda, id, 300);
            List<Double> seen = ticked(agenda, id, 300);
            assertThat(seen).hasSameSizeAs(told).isNotEmpty();
            for (int i = 0; i < told.size(); i++) {
                assertThat(seen.get(i) - told.get(i)).isBetween(-0.001, 0.02);
            }
        }
    }

    @Test
    void aCoveredEventStartsWhenTheWinnerEndsOrNotAtAll() {
        // From midnight minus 0.2 the winner holds 144 game minutes, a tenth of a day.
        SkyAgenda agenda = agenda(
                night("test:low").build(),
                night("test:top").minutes(144).rank(1).build());

        assertThat(agenda.next(EARTH, "test:low", 2.5).orElseThrow().start()).isCloseTo(2.9, within());
        assertThat(agenda.forecast(EARTH, 2.5, 1))
                .extracting(
                        one -> one.event().id(),
                        SkyForecast.Due::start,
                        one -> one.coveredBy().map(SkyEvent::id))
                .first()
                .satisfies(first -> assertThat(first.toList().get(0)).isEqualTo("test:top"));

        SkyAgenda covered =
                agenda(night("test:low").build(), night("test:top").rank(1).build());
        assertThat(covered.next(EARTH, "test:low", 2.5)).isEmpty();
        assertThat(covered.forecast(EARTH, 2.5, 1)).anySatisfy(one -> {
            assertThat(one.event().id()).isEqualTo("test:low");
            assertThat(one.coveredBy().map(SkyEvent::id)).contains("test:top");
        });
    }

    private static org.assertj.core.data.Offset<Double> within() {
        return org.assertj.core.data.Offset.offset(1e-9);
    }

    @Test
    void aRuleThatCannotBeForecastIsRefused() {
        assertThatThrownBy(() -> night("test:a").atLeast(101).build()).hasMessageContaining("atLeast");
        assertThatThrownBy(() -> SkyEvent.builder("test:a", "a", SkyMoment.LUNAR_ECLIPSE)
                        .atLeast(2)
                        .build())
                .hasMessageContaining("atLeast");
        assertThatThrownBy(() ->
                        night("test:a").places("test:one").moon(MoonPhase.FULL).build())
                .hasMessageContaining("moon");
        assertThatThrownBy(() -> SkyEvent.builder("test:a", "a", SkyMoment.ANY_TIME)
                        .moon(MoonPhase.FULL)
                        .build())
                .hasMessageContaining("moon");
    }
}
