package net.ofatech.multiversaltale.fakes;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;

/** An airless moon, a fog nobody measured and a green place with good air. */
public final class TestPlaces {

    public static final String MOON = "test_moon";
    public static final String FOG = "test_fog";
    public static final String GREEN = "test_green";

    private TestPlaces() {}

    public static Places all() {
        List<PlaceSheet> sheets = List.of(
                place("test:moon", known(3e-10), new Fact.Unknown<>("?")),
                place("test:fog", new Fact.Unknown<>("?"), new Fact.Unknown<>("?")),
                place("test:green", known(101_325.0), known(Map.of("N2", 0.79, "O2", 0.21))));
        return Places.withoutOwners(() -> new PlaceCatalog(sheets, List.of()));
    }

    private static PlaceSheet place(String id, Fact<Double> pressure, Fact<Map<String, Double>> air) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                id,
                "name",
                "terrain",
                "weather",
                unknown,
                pressure,
                air,
                known(116.0),
                unknown,
                known(1361.0),
                unknown,
                known(500.0),
                false,
                List.of());
    }

    private static <T> Fact<T> known(T value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }
}
