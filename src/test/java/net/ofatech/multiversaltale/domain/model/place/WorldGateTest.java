package net.ofatech.multiversaltale.domain.model.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class WorldGateTest {

    private static final Optional<String> BROKEN = Optional.of("broken");

    @Test
    void anOrdinaryWorldIsLeftAloneAlsoWhenPlacesWantItsName() {
        assertThat(WorldGate.closed(false, false, false, true, () -> BROKEN)).isEmpty();
        assertThat(WorldGate.closed(false, false, false, false, () -> BROKEN)).isEmpty();
        // As before: a world of another mod's place without our file is not looked at.
        assertThat(WorldGate.closed(false, false, true, false, () -> BROKEN)).isEmpty();
    }

    @Test
    void aDisputeKeepsAWorldWithOurFileOrThatListsUsClosed() {
        assertThat(WorldGate.closed(false, true, false, true, Optional::empty)).isPresent();
        assertThat(WorldGate.closed(false, false, true, true, Optional::empty)).isPresent();
        assertThat(WorldGate.closed(true, false, false, true, () -> BROKEN)).isPresent();
    }

    @Test
    void aWorldOfOursIsChecked() {
        assertThat(WorldGate.closed(true, false, false, false, () -> BROKEN)).isEqualTo(BROKEN);
        assertThat(WorldGate.closed(false, true, false, false, () -> BROKEN)).isEqualTo(BROKEN);
        assertThat(WorldGate.closed(true, true, true, false, Optional::empty)).isEmpty();
    }
}
