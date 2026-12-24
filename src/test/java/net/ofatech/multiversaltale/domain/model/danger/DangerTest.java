package net.ofatech.multiversaltale.domain.model.danger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DangerTest {

    private static final Optional<String> DEATH = Optional.of("died");

    @ParameterizedTest
    @CsvSource({
        "toxin, 10, 0, 0, id",
        "My:toxin, 10, 0, 0, id",
        "mymod:to xin, 10, 0, 0, id",
        "mymod:toxin, 0, 0, 0, secondsToFull",
        "mymod:toxin, 0.5, 0, 0, secondsToFull",
        "mymod:toxin, 86401, 0, 0, secondsToFull",
        "mymod:toxin, NaN, 0, 0, secondsToFull",
        "mymod:toxin, 10, -0.1, 0, firstSign",
        "mymod:toxin, 10, 1.1, 0, firstSign",
        "mymod:toxin, 10, NaN, 0, firstSign",
        "mymod:toxin, 10, 0, -1, harmPerSecond",
        "mymod:toxin, 10, 0, 1001, harmPerSecond",
        "mymod:toxin, 10, 0, NaN, harmPerSecond",
        "mymod:toxin, 10, 0, Infinity, harmPerSecond",
    })
    void aWrongValueIsRefusedNamingItsField(String id, double seconds, double sign, double harm, String field) {
        assertThatThrownBy(() -> danger(id, seconds, sign, harm, DEATH))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith(field);
    }

    @Test
    void theEndsOfTheRangesAreAllowed() {
        assertThatCode(() -> danger("my.mod_1:toxin-2", 1, 0, 0, DEATH)).doesNotThrowAnyException();
        assertThatCode(() -> danger("mymod:toxin", 86_400, 1, 1000, DEATH)).doesNotThrowAnyException();
    }

    @Test
    void aDangerThatTakesHealthNeedsADeathText() {
        assertThatThrownBy(() -> danger("mymod:toxin", 10, 0, 0.1, Optional.empty()))
                .hasMessageStartingWith("death");
        assertThatCode(() -> danger("mymod:toxin", 10, 0, 0, Optional.empty())).doesNotThrowAnyException();
    }

    @Test
    void aBlankTextIsRefused() {
        assertThatThrownBy(() -> new Danger(
                        "mymod:toxin",
                        " ",
                        10,
                        0,
                        0,
                        Optional.empty(),
                        Optional.empty(),
                        false,
                        false,
                        new Danger.Texts("a", Optional.empty(), "b", Optional.empty())))
                .hasMessageStartingWith("title");
        assertThatThrownBy(() -> new Danger.Texts("", Optional.empty(), "b", Optional.empty()))
                .hasMessageStartingWith("firstSign");
        assertThatThrownBy(() -> new Danger.Texts("a", Optional.empty(), " ", Optional.empty()))
                .hasMessageStartingWith("harm");
    }

    @Test
    void onlyOurAirUsesTheBreathBarSoItsMeterNeverFills() {
        Meters.Step step = Meters.EMPTY.after(Danger.OURS, Map.of(Danger.AIR, 1.0), 5);

        assertThat(step.meters()).isEqualTo(Meters.EMPTY);
        assertThat(step.harm()).isEmpty();
    }

    @Test
    void anAddonThatNamesOneOfOursAsOppositeDoesNotBreakOurPair() {
        Danger warm = new Danger(
                "aaa:warm",
                "Warm",
                10,
                0,
                0,
                Optional.empty(),
                Optional.of(Danger.COLD.id()),
                false,
                false,
                new Danger.Texts("a", Optional.empty(), "b", Optional.empty()));

        Meters meters = Meters.EMPTY
                .after(java.util.List.of(Danger.COLD, Danger.HEAT, warm), Map.of(Danger.COLD, 1.0), 6)
                .meters()
                .after(java.util.List.of(Danger.COLD, Danger.HEAT, warm), Map.of(Danger.HEAT, 1.0), 2)
                .meters();

        assertThat(meters.of(Danger.COLD)).isZero();
    }

    @Test
    void anAddonThatNamesOurAirAsOppositeStillFills() {
        Danger smoke = new Danger(
                "mymod:smoke",
                "Smoke",
                10,
                0,
                0,
                Optional.empty(),
                Optional.of(Danger.AIR.id()),
                false,
                false,
                new Danger.Texts("a", Optional.empty(), "b", Optional.empty()));

        Meters meters = Meters.EMPTY
                .after(java.util.List.of(Danger.AIR, smoke), Map.of(Danger.AIR, 1.0, smoke, 1.0), 5)
                .meters();

        assertThat(meters.of(smoke)).isEqualTo(0.5);
    }

    private static Danger danger(String id, double seconds, double sign, double harm, Optional<String> death) {
        return new Danger(
                id,
                "Toxin",
                seconds,
                sign,
                harm,
                Optional.empty(),
                Optional.empty(),
                false,
                false,
                new Danger.Texts("first", Optional.empty(), "harm", death));
    }
}
