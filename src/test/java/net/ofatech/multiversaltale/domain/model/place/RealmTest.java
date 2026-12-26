package net.ofatech.multiversaltale.domain.model.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Realm.Channel;
import net.ofatech.multiversaltale.domain.model.place.Realm.Crossing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RealmTest {

    private static Optional<Realm> realm(String id, Crossing crossing) {
        return Optional.of(new Realm(id, "n", "test:rock", Map.of(Channel.CHAT, crossing), false, false, false));
    }

    @ParameterizedTest
    @CsvSource({"BOTH,true,true", "IN,true,false", "OUT,false,true", "NONE,false,false"})
    void eachCrossingSaysWhichWayPasses(Crossing crossing, boolean fromOutside, boolean fromInside) {
        Optional<Realm> veil = realm("test:veil", crossing);

        assertThat(Realm.reaches(Channel.CHAT, Optional.empty(), veil)).isEqualTo(fromOutside);
        assertThat(Realm.reaches(Channel.CHAT, veil, Optional.empty())).isEqualTo(fromInside);
    }

    @Test
    void theSameLayerAlwaysReachesItselfAndAnUnnamedChannelIsKeptApart() {
        Optional<Realm> veil = realm("test:veil", Crossing.NONE);

        assertThat(Realm.reaches(Channel.CHAT, veil, veil)).isTrue();
        assertThat(Realm.reaches(Channel.CHAT, Optional.empty(), Optional.empty()))
                .isTrue();
        assertThat(Realm.reaches(Channel.VOICE, veil, Optional.empty())).isFalse();
    }

    @Test
    void betweenTwoRealmsBothMustLetItPass() {
        Optional<Realm> open = realm("test:open", Crossing.BOTH);
        Optional<Realm> closed = realm("test:closed", Crossing.NONE);
        Optional<Realm> takesIn = realm("test:in", Crossing.IN);
        Optional<Realm> letsOut = realm("test:out", Crossing.OUT);

        assertThat(Realm.reaches(Channel.CHAT, open, closed)).isFalse();
        assertThat(Realm.reaches(Channel.CHAT, closed, open)).isFalse();
        assertThat(Realm.reaches(Channel.CHAT, letsOut, takesIn)).isTrue();
        assertThat(Realm.reaches(Channel.CHAT, takesIn, letsOut)).isFalse();
    }
}
