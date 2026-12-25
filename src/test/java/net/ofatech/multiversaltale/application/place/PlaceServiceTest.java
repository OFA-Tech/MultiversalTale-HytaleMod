package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.Test;

class PlaceServiceTest {

    private final Places places = TestPlaces.all();
    private final PlaceWorlds worlds = new PlaceWorlds(
            places,
            place -> CompletableFuture.failedFuture(new IllegalStateException("no such terrain")),
            new RecordingLog(),
            new net.ofatech.multiversaltale.fakes.FakeClock());
    private final PlaceService service = new PlaceService(places, worlds, null, (player, node) -> false, null);

    @Test
    void noOtherModAddsAPlaceUnderOurId() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.register("multiversaltale", 0, "{}"))
                .hasMessage("the mod id multiversaltale is ours");
    }

    @Test
    void listsThePlacesAndSaysWhyOneCannotBeOpened() {
        worlds.open(places.get("test:fog").orElseThrow());

        assertThat(service.list()).extracting(PlaceSheet::id).isEqualTo(List.of("test:fog", "test:green", "test:moon"));
        assertThat(service.whyUnavailable("test:fog")).contains("no such terrain");
        assertThat(service.whyUnavailable("test:moon")).isEmpty();
        assertThat(service.whyUnavailable("test:nowhere")).isEmpty();
    }

    @Test
    void onlyAPlayerWithTheRightReloads() {
        assertThat(service.reload(new PlayerId(UUID.randomUUID())).isFailure()).isTrue();
    }
}
