package net.ofatech.multiversaltale.domain.model.space;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import org.junit.jupiter.api.Test;

class StrandedTest {

    private static final Suit EMPTY = Suit.basic(0);
    private static final Suit FULL = Suit.basic(Suit.BASIC_GAS);
    private static final BooleanSupplier YES = () -> true;
    private static final BooleanSupplier NO = () -> false;
    private static final BooleanSupplier FAILS = () -> {
        throw new IllegalStateException("broken mod");
    };

    @Test
    void floatingWithNothingNearAndNoGasIsHelpless() {
        assertThat(Stranded.helpless(true, false, false, EMPTY, List.of())).isTrue();
    }

    @Test
    void eachMissingConditionMeansNotHelpless() {
        assertThat(Stranded.helpless(false, false, false, EMPTY, List.of())).isFalse();
        assertThat(Stranded.helpless(true, true, false, EMPTY, List.of())).isFalse();
        assertThat(Stranded.helpless(true, false, false, FULL, List.of())).isFalse();
    }

    @Test
    void anotherWayToMoveMeansNotHelpless() {
        assertThat(Stranded.helpless(true, false, false, EMPTY, List.of(NO, YES)))
                .isFalse();
        assertThat(Stranded.helpless(true, false, false, EMPTY, List.of(NO))).isTrue();
    }

    @Test
    void aSuitWithoutThrustersIsHelplessEvenWithAllItsGas() {
        Suit noThrusters = new Suit(FULL.covers(), Suit.BASIC_GAS, Suit.BASIC_GAS, false);

        assertThat(Stranded.helpless(true, false, false, noThrusters, List.of()))
                .isTrue();
        assertThat(Stranded.helpless(true, false, false, noThrusters, List.of(YES)))
                .isFalse();
    }

    @Test
    void aModThatFailsCountsAsNoAnswer() {
        assertThat(Stranded.helpless(true, false, false, EMPTY, List.of(FAILS))).isTrue();
        assertThat(Stranded.helpless(true, false, false, EMPTY, List.of(FAILS, YES)))
                .isFalse();
    }

    @Test
    void whoPassedOutCannotMoveWhateverTheyHave() {
        assertThat(Stranded.helpless(true, false, true, FULL, List.of(YES))).isTrue();
        assertThat(Stranded.helpless(true, true, true, FULL, List.of())).isFalse();
    }

    @Test
    void strandedOnlyAfterTenSecondsInARow() {
        Stranded nine = Stranded.NOT.after(true, 9);

        assertThat(nine.now()).isFalse();
        assertThat(nine.after(true, 1).now()).isTrue();
        assertThat(nine.after(false, 1).after(true, 9).now()).isFalse();
    }
}
