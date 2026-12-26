package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SpaceAreasTest {

    @TempDir
    Path folder;

    private String world = "default";

    @Test
    void aNewStationGoesWithTheBodyItsOwnerIsOn() throws Exception {
        PlaceCatalog catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        Places places = Places.withoutOwners(() -> catalog);
        SpaceAreas areas = new SpaceAreas(
                places,
                new NoMovers() {
                    @Override
                    public Optional<Spot> feet(PlayerId player) {
                        return Optional.of(new Spot(world, 0, 0, 0));
                    }
                },
                new OneWorldLayouts(folder, new RecordingLog()));
        PlayerId ana = PlayerId.of(UUID.randomUUID());

        // Before the areas are built there is only the Moon to go with.
        assertThat(areas.linkFor(ana)).isEqualTo("multiversaltale:moon");
        areas.build(Optional.empty());

        assertThat(areas.linkFor(ana)).isEqualTo("multiversaltale:earth");
        world = places.get("multiversaltale:mars").orElseThrow().worldName();
        assertThat(areas.linkFor(ana)).isEqualTo("multiversaltale:mars");
        // In open space everybody has arrived at the Moon so far.
        world = places.get("multiversaltale:open_space").orElseThrow().worldName();
        assertThat(areas.linkFor(ana)).isEqualTo("multiversaltale:moon");
    }
}
