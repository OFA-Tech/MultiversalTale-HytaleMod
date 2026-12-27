package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Exposure;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.fakes.FakeBody;
import org.junit.jupiter.api.Test;

class PlaceExposureTest {

    private final Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space()), List.of()));
    private final PlaceExposure exposure = new PlaceExposure(places, SettledAir.of(places));
    private final FakeBody body = new FakeBody(new Spot("test_space", 0, 0, 0));

    @Test
    void sunlightHeatsAndABlockGivesShade() {
        body.inSun = true;
        assertHeated(true);

        body.inSun = false;
        assertHeated(false);
    }

    @Test
    void nightIsShade() {
        body.inSun = true;
        body.night = true;

        assertHeated(false);
    }

    @Test
    void aPlanetGivesShadeOnlyBehindIt() {
        body.inSun = true;

        body.head = new Spot("test_space", 500, 0, 9);
        assertHeated(false);
        body.head = new Spot("test_space", 500, 0, 11);
        assertHeated(true);
        body.head = new Spot("test_space", 500, 200, 0);
        assertHeated(true);
        body.head = new Spot("test_space", 500, 105, 0);
        assertHeated(false);
    }

    @Test
    void inOpenSpaceTheLightAtTheSpotDecidesNotTheSheets() {
        body.inSun = true;
        exposure.use(head -> Optional.of(lit(12_000, false)));
        assertThat(exposure.of(body).strength(Danger.HEAT)).isGreaterThan(0);
        assertThat(exposure.of(body).strength(Danger.COLD)).isZero();

        exposure.use(head -> Optional.of(lit(12_000, true)));
        assertThat(exposure.of(body).strength(Danger.HEAT)).isZero();

        exposure.use(head -> Optional.of(lit(1_361, false)));
        assertThat(exposure.of(body).strength(Danger.COLD)).isEqualTo(1);
    }

    @Test
    void theHeatIsThatOfTheStarsNothingIsInTheWayOf() {
        body.inSun = true;
        SpaceAreas.Ray sun = new SpaceAreas.Ray(10_000, new Vec(1, 0, 0), false);
        SpaceAreas.Ray other = new SpaceAreas.Ray(10_000, new Vec(0, 0, 1), false);
        exposure.use(head -> Optional.of(new SpaceAreas.Light(20_000, List.of(sun, other))));
        double both = exposure.of(body).strength(Danger.HEAT);

        body.wall = other.toSun();
        double one = exposure.of(body).strength(Danger.HEAT);

        assertThat(both).isEqualTo(1);
        assertThat(one).isBetween(0.05, 0.2);
    }

    private static SpaceAreas.Light lit(double light, boolean shaded) {
        return new SpaceAreas.Light(light, List.of(new SpaceAreas.Ray(light, new Vec(1, 0, 0), shaded)));
    }

    @Test
    void otherWorldsHaveNoDanger() {
        body.head = new Spot("default", 0, 0, 0);

        Exposure here = exposure.of(body);

        assertThat(Danger.OURS).allMatch(danger -> here.strength(danger) == 0);
    }

    private void assertHeated(boolean expected) {
        Exposure here = exposure.of(body);
        assertThat(here.strength(Danger.HEAT) > 0.9).isEqualTo(expected);
        // So near a star, shade is the way out of the heat and is not cold.
        assertThat(here.strength(Danger.COLD)).isZero();
    }

    @Test
    void theWorstOfAHotPlaceIsItsHeat() {
        assertThat(exposure.worst(space()).strength(Danger.HEAT)).isEqualTo(1);
    }

    /** A room, or any other air, keeps its own temperature: the star's light decides in vacuum only. */
    @Test
    void aFloatingPlaceWithAirIsNotColdForBeingFarFromAStar() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet cabin = new PlaceSheet(
                "test:cabin",
                "name",
                "none",
                "weather",
                unknown,
                known(101_325),
                new Fact.Unknown<>("?"),
                known(293),
                known(293),
                known(1361),
                unknown,
                unknown,
                true,
                List.of());

        assertThat(exposure.worst(cabin).strength(Danger.COLD)).isZero();
    }

    /** A breathable own-land realm: its sheet's temperatures count even with air to breathe. */
    @Test
    void anOwnLandRealmWithAirToBreatheBurnsAndFreezesFromItsSheet() {
        Places hellish = Places.withoutOwners(() -> new PlaceCatalog(List.of(hell(Optional.of(true))), List.of()));
        PlaceExposure hot = new PlaceExposure(hellish, SettledAir.of(hellish));
        FakeBody body = new FakeBody(new Spot("test_hell", 0, 0, 0));

        body.inSun = false;
        assertThat(hot.of(body).strength(Danger.COLD)).isCloseTo(0.5, within(0.01));
        assertThat(hot.of(body).strength(Danger.HEAT)).isZero();

        body.inSun = true;
        assertThat(hot.of(body).strength(Danger.HEAT)).isCloseTo(0.5, within(0.01));
        assertThat(hot.of(body).strength(Danger.COLD)).isZero();
    }

    @Test
    void theSameSheetWithoutTheRealmMarkerStaysHarmless() {
        Places harmless = Places.withoutOwners(() -> new PlaceCatalog(List.of(hell(Optional.empty())), List.of()));
        PlaceExposure exposure = new PlaceExposure(harmless, SettledAir.of(harmless));

        assertThat(exposure.worst(hell(Optional.empty())).strength(Danger.HEAT)).isZero();
        assertThat(exposure.worst(hell(Optional.empty())).strength(Danger.COLD)).isZero();
    }

    @Test
    void addingOrRemovingTheRealmMarkerOnReloadChangesTheDanger() {
        FakeBody body = new FakeBody(new Spot("test_hell", 0, 0, 0));
        body.inSun = true;

        PlaceExposure withoutRealm = new PlaceExposure(
                Places.withoutOwners(() -> new PlaceCatalog(List.of(hell(Optional.empty())), List.of())),
                SettledAir.of(
                        Places.withoutOwners(() -> new PlaceCatalog(List.of(hell(Optional.empty())), List.of()))));
        assertThat(withoutRealm.of(body).strength(Danger.HEAT)).isZero();

        PlaceExposure withRealm = new PlaceExposure(
                Places.withoutOwners(() -> new PlaceCatalog(List.of(hell(Optional.of(true))), List.of())),
                SettledAir.of(
                        Places.withoutOwners(() -> new PlaceCatalog(List.of(hell(Optional.of(true))), List.of()))));
        assertThat(withRealm.of(body).strength(Danger.HEAT)).isCloseTo(0.5, within(0.01));
    }

    @Test
    void leavingTheRealmStopsTheHeatLikeLeavingAnyHotPlace() {
        Places hellish = Places.withoutOwners(() -> new PlaceCatalog(List.of(hell(Optional.of(true))), List.of()));
        PlaceExposure hot = new PlaceExposure(hellish, SettledAir.of(hellish));
        FakeBody body = new FakeBody(new Spot("test_hell", 0, 0, 0));
        body.inSun = true;

        assertThat(hot.of(body).strength(Danger.HEAT)).isPositive();

        body.head = new Spot("default", 0, 0, 0);
        assertThat(hot.of(body).strength(Danger.HEAT)).isZero();
        assertThat(hot.of(body).strength(Danger.COLD)).isZero();
        assertThat(Danger.OURS).allMatch(danger -> hot.of(body).strength(danger) == 0);
    }

    @Test
    void aPlanetWithBreathableAirAndExtremeTemperaturesStillDoesNothing() {
        Places harmless = Places.withoutOwners(() -> new PlaceCatalog(List.of(hell(Optional.empty())), List.of()));
        PlaceExposure exposure = new PlaceExposure(harmless, SettledAir.of(harmless));

        PlaceSheet furnace = hell(Optional.empty());
        assertThat(exposure.worst(furnace).strength(Danger.HEAT)).isZero();
        assertThat(exposure.worst(furnace).strength(Danger.COLD)).isZero();
    }

    private static PlaceSheet hell(Optional<Boolean> realm) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        Map<String, Double> air = Map.of("O2", 0.21);
        return new PlaceSheet(
                "test:hell",
                "name",
                "none",
                "weather",
                unknown,
                known(101_325),
                known(air),
                known(194.65),
                known(356.15),
                known(1_361),
                unknown,
                unknown,
                false,
                List.of(),
                Map.of(),
                unknown,
                List.of(),
                Starlight.DEFAULT,
                realm,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private static <T> Fact<T> known(T value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    private static PlaceSheet space() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "test:space",
                "name",
                "none",
                "weather",
                unknown,
                known(0),
                new Fact.Unknown<>("?"),
                known(116),
                unknown,
                known(18_000),
                unknown,
                unknown,
                true,
                List.of(new Body("test:moon", new Vec(500, 100, 0), 10)));
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }
}
