package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.entity.entities.player.data.PlayerRespawnPointData;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import org.joml.Vector3d;
import org.joml.Vector3i;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BedLandingTest {

    @ParameterizedTest
    @CsvSource({
        "moon, 10.25, 80.5, -19.25, true",
        "moon, 10.51, 80.01, -18.49, true",
        "moon, 10.5101, 80, -18.5, false",
        "moon, 8.5, 80, -21.5, true",
        "moon, 10.5, 80, -19.5, false",
        "moon, 13.5, 80, -19.5, false",
        "moon, 11.25, 80, -19.5, false",
        "moon, 11.5, 80.011, -19.5, false",
        "mars, 10.25, 80.5, -19.25, false"
    })
    void matchesOnlySavedOrEngineRingSpots(String world, double x, double y, double z, boolean matches) {
        BedLanding bed = new BedLanding(new Spot("moon", 10.25, 80.5, -19.25), new Cell(10, 80, -20));
        assertThat(bed.matches(new Spot(world, x, y, z))).isEqualTo(matches);
    }

    @Test
    void theSecondSavedPointCanBeTheOneTheEngineChose() {
        var first = new PlayerRespawnPointData(new Vector3i(1, 80, -20), new Vector3d(1.5, 80.5, -19.5), "First");
        var second = new PlayerRespawnPointData(new Vector3i(10, 80, -20), new Vector3d(10.25, 80.5, -19.25), "Second");
        assertThat(BedLanding.matchesAny(
                        new Spot("moon", 10.25, 80.5, -19.25), new PlayerRespawnPointData[] {first, second}))
                .isTrue();
    }

    @Test
    void oldPlayerDataWithoutRespawnPointsHasNoBed() {
        assertThat(BedLanding.matchesAny(new Spot("moon", 10.25, 80.5, -19.25), null))
                .isFalse();
    }
}
