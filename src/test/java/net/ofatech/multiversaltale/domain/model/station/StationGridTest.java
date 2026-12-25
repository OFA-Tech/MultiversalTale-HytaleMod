package net.ofatech.multiversaltale.domain.model.station;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StationGridTest {

    @Test
    void aThousandStationsHaveSpotsOfTheirOwnOutsideTheMoonAndWithinEightThousandBlocks() {
        Set<String> seen = new HashSet<>();
        for (int spot = 0; spot < 1000; spot++) {
            int x = StationGrid.x(spot);
            int z = StationGrid.z(spot);
            assertThat(seen.add(x + " " + z)).as("spot %s", spot).isTrue();
            assertThat(x).isBetween(1024, 1024 + 31 * 256);
            assertThat(z).isBetween(0, 31 * 256);
            assertThat(x % 256).isZero();
            assertThat(z % 256).isZero();
        }
    }

    @Test
    void theFirstSpotsFillOutwardFromTheStart() {
        assertThat(StationGrid.x(0)).isEqualTo(1024);
        assertThat(StationGrid.z(0)).isZero();
        for (int spot = 0; spot < 4; spot++) {
            assertThat(StationGrid.x(spot)).isLessThanOrEqualTo(1280);
            assertThat(StationGrid.z(spot)).isLessThanOrEqualTo(256);
        }
    }
}
