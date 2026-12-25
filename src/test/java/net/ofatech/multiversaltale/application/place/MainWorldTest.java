package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.fakes.FakeBody;
import org.junit.jupiter.api.Test;

/** The main world's values are only told. Even deadly ones must do nothing there. */
class MainWorldTest {

    private final Places places =
            Places.withoutOwners(() -> new PlaceCatalog(List.of(), List.of(), List.of(), Optional.of(deadly())));
    private final PlaceExposure exposure = new PlaceExposure(places, SettledAir.of(places));
    private final FakeBody body = new FakeBody(new Spot("default", 0, 0, 0));

    @Test
    void theMainWorldIsNeverOneOfThePlaces() {
        places.reload();

        assertThat(places.main()).isPresent();
        // Gravity, clocks, travel and the Places page all start from these.
        assertThat(places.all()).isEmpty();
        assertThat(places.get("multiversaltale:earth")).isEmpty();
        assertThat(places.in("default")).isEmpty();
    }

    @Test
    void nothingThereIsADangerAndNoAirRuleApplies() {
        places.reload();
        body.inSun = true;

        assertThat(exposure.of(body).strengths()).isEmpty();
        assertThat(SettledAir.of(places).fillsSuits(body.player(), body.head())).isTrue();
        assertThat(SettledAir.of(places).around(body.player(), body.head()).air())
                .isEqualTo(Air.UNKNOWN);
    }

    private static PlaceSheet deadly() {
        return new PlaceSheet(
                "multiversaltale:earth",
                "name",
                "",
                "",
                known(0.1),
                known(0.0),
                new Fact.Known<>(Map.of(), "", Optional.empty()),
                known(3.0),
                known(900.0),
                known(9000.0),
                known(30.0),
                known(1000.0),
                true,
                List.of());
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }
}
