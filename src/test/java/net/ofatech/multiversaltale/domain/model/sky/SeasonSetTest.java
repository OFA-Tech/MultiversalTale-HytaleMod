package net.ofatech.multiversaltale.domain.model.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SeasonSetTest {

    private static final SeasonSet FOUR = new SeasonSet(
            "test:four", List.of(season("spring", 1), season("summer", 1), season("autumn", 1), season("winter", 1)));

    @Test
    void sharesTooBigToAddUpAreRefused() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SeasonSet(
                        "test:big",
                        List.of(new Season("a", "A", Double.MAX_VALUE, 1), new Season("b", "B", Double.MAX_VALUE, 1))));
    }

    @ParameterizedTest
    @CsvSource({
        "0, spring",
        "0.2499, spring",
        "0.25, summer",
        "0.5, autumn",
        "0.7499, autumn",
        "0.75, winter",
        "0.9999, winter"
    })
    void equalSharesSplitTheYearEvenly(double yearPart, String id) {
        assertThat(FOUR.at(yearPart).season().id()).isEqualTo(id);
    }

    @Test
    void aSeasonWithTwiceTheShareIsTwiceAsLong() {
        SeasonSet set = new SeasonSet("test:two", List.of(season("wet", 1), season("dry", 2)));

        SeasonSet.Current dry = set.at(0.5);

        assertThat(dry.season().id()).isEqualTo("dry");
        assertThat(dry.start()).isCloseTo(1 / 3.0, within(1e-9));
        assertThat(dry.end()).isEqualTo(1);
    }

    @Test
    void roundingNeverLeavesTheEndOfTheYearWithoutASeason() {
        List<Season> many = new ArrayList<>();
        for (int i = 0; i < 49; i++) {
            many.add(season("s" + i, 0.1));
        }

        SeasonSet.Current last = new SeasonSet("test:many", many).at(Math.nextDown(1.0));

        assertThat(last.season().id()).isEqualTo("s48");
        assertThat(last.end()).isEqualTo(1);
    }

    @Test
    void laterChangesToTheListDoNotReachTheSet() {
        List<Season> seasons = new ArrayList<>(List.of(season("only", 1)));
        SeasonSet set = new SeasonSet("test:one", seasons);
        seasons.clear();

        assertThat(set.seasons()).hasSize(1);
    }

    @Test
    void aSetNeedsSeasonsWithDifferentIds() {
        assertThatIllegalArgumentException().isThrownBy(() -> new SeasonSet("test:none", List.of()));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SeasonSet("test:same", List.of(season("wet", 1), season("wet", 1))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"four", "Test:four", "test:", ""})
    void aSetNeedsAnIdWithItsMod(String id) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SeasonSet(id, List.of(season("wet", 1))));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
    void aShareIsAboveZero(double share) {
        assertThatIllegalArgumentException().isThrownBy(() -> season("wet", share));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, 0.09, 5.01, Double.NaN})
    void cropsNeverStopAndNeverExplode(double crops) {
        assertThatIllegalArgumentException().isThrownBy(() -> new Season("wet", "Wet", 1, crops));
    }

    @Test
    void theLimitsForCropsAreAllowed() {
        assertThat(new Season("wet", "Wet", 1, 0.1).crops()).isEqualTo(0.1);
        assertThat(new Season("wet", "Wet", 1, 5).crops()).isEqualTo(5);
    }

    @Test
    void aSeasonNeedsAnIdAndAName() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Season("Wet Time", "Wet", 1, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Season("wet", " ", 1, 1));
    }

    private static Season season(String id, double share) {
        return new Season(id, id, share, 1);
    }
}
