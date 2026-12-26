package net.ofatech.multiversaltale.domain.model.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.Test;

class WorldGateTest {

    private static final Optional<String> BROKEN = Optional.of("broken");

    @Test
    void terrainNeedsItsFileAndEveryBiomeThatFileNames() {
        Function<String, Optional<List<String>>> files =
                terrain -> terrain.equals("Hills") ? Optional.of(List.of("Plain", "Gone")) : Optional.empty();

        assertThat(WorldGate.terrainProblem("Hills", files, biome -> true)).isEmpty();
        assertThat(WorldGate.terrainProblem("Hills", files, "Plain"::equals))
                .contains("the terrain file Hills names the biome Gone, which does not exist");
        assertThat(WorldGate.terrainProblem("Peaks", files, biome -> true)).contains("there is no terrain file Peaks");
        assertThat(WorldGate.terrainProblem("none", files, biome -> false)).isEmpty();
    }

    @Test
    void theMissingFilesOfAPlaceNameTheFileAndThePlace() {
        PlaceSheet moon = TestPlaces.all().get("test:moon").orElseThrow();
        Function<String, Optional<List<String>>> none = terrain -> Optional.empty();

        assertThat(WorldGate.missingFiles(moon, weather -> false, none, biome -> true))
                .hasSize(2)
                .first()
                .asString()
                .startsWith("test:moon: there is no weather file " + moon.weather());
        assertThat(WorldGate.missingFiles(
                        moon, weather -> true, terrain -> Optional.of(List.of("Gone")), biome -> false))
                .singleElement()
                .asString()
                .startsWith("test:moon: the terrain file " + moon.terrain() + " names the biome Gone");
        assertThat(WorldGate.missingFiles(moon, weather -> true, terrain -> Optional.of(List.of()), biome -> true))
                .isEmpty();
    }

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
