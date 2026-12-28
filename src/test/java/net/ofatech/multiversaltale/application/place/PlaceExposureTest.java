package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Exposure;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlaceExposureTest {

    private final Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space(), ground()), List.of()));
    private final PlaceExposure exposure = new PlaceExposure(places, SettledAir.of(places));
    private final FakeBody body = new FakeBody(new Spot("test_space", 0, 0, 0));
    private static final Fact<Map<String, Double>> UNKNOWN_AIR = new Fact.Unknown<Map<String, Double>>("?");

    /** A cold place with breathable air: its own cold does nothing, but cold water can still bite. */
    private static final PlaceSheet COLD_BREATHABLE = coldBreathable();
    /** A cold place with air nobody can breathe: rooms search and fill it. */
    private static final PlaceSheet COLD_AIRLESS = coldAirless();

    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings roomSettings = new FakePlaceSettings();
    private final Places breathablePlaces =
            Places.withoutOwners(() -> new PlaceCatalog(List.of(COLD_BREATHABLE), List.of()));
    private final Places airlessPlaces = Places.withoutOwners(() -> new PlaceCatalog(List.of(COLD_AIRLESS), List.of()));
    private final Rooms breathableRooms = new Rooms(breathablePlaces, clock, Runnable::run);
    private final Rooms airlessRooms = new Rooms(airlessPlaces, clock, Runnable::run);
    private final Arrivals arrivals = new Arrivals(clock, Duration.ofSeconds(10));
    private final PlaceAir breathableAir = new PlaceAir(breathablePlaces, breathableRooms, arrivals);
    private final PlaceAir airlessAir = new PlaceAir(airlessPlaces, airlessRooms, arrivals);
    private final PlaceExposure breathableExposure = new PlaceExposure(breathablePlaces, breathableAir);
    private final PlaceExposure airlessExposure = new PlaceExposure(airlessPlaces, airlessAir);
    private final FakeBody breathableBody = new FakeBody(new Spot("test_cold_breathable", 0, 0, 0));
    private final FakeBody airlessBody = new FakeBody(new Spot("test_cold_airless", 0, 0, 0));

    private static final Cell MACHINE = new Cell(0, 100, 0);
    private static final Spot INSIDE = new Spot("test_cold_airless", 0.5, 100.5, 0.5);
    private static final Spot INSIDE_BREATHABLE = new Spot("test_cold_breathable", 0.5, 100.5, 0.5);
    private final ClosedBlocks blocks = new ClosedBlocks();

    @BeforeEach
    void startRooms() {
        breathableRooms.start(roomSettings, new RecordingLog());
        airlessRooms.start(roomSettings, new RecordingLog());
    }

    @Test
    void sunlightHeatsAndABlockGivesShade() {
        body.inSun = true;
        assertHeated(true);

        body.inSun = false;
        assertHeated(false);
    }

    @Test
    void nightIsShade() {
        body.head = new Spot("test_ground", 0, 0, 0);
        body.night = true;

        assertHeated(false);
    }

    @Test
    void atNightAFloatingPlaceIsStillInTheSun() {
        body.head = new Spot("test_space", 0, 0, 0);
        body.inSun = true;
        body.night = true;

        assertHeated(true);
    }

    @Test
    void blockTowardsTheSunShadesAFloatingPlace() {
        body.head = new Spot("test_space", 0, 0, 0);
        body.inSun = true;
        body.night = true;

        // Without the wall it is heated.
        body.wall = null;
        assertThat(exposure.of(body).strength(Danger.HEAT)).isGreaterThan(0);
        // Towards the sun it is shaded.
        body.wall = PlaceExposure.NOON_SUN;
        assertThat(exposure.of(body).strength(Danger.HEAT)).isZero();
    }

    @Test
    void aPlanetBetweenShadesAFloatingPlace() {
        Vec centre = new Vec(500, 100, 0);
        Vec behind = centre.minus(PlaceExposure.NOON_SUN.times(100));
        body.inSun = true;
        body.night = true;

        // Beside the planet's shadow line: heated.
        body.head = new Spot("test_space", behind.x() + 11, behind.y(), behind.z());
        assertThat(exposure.of(body).strength(Danger.HEAT)).isGreaterThan(0);
        // Behind the planet: shaded.
        body.head = new Spot("test_space", behind.x() + 9, behind.y(), behind.z());
        assertThat(exposure.of(body).strength(Danger.HEAT)).isZero();
    }

    @Test
    void aPlanetGivesShadeOnlyBehindIt() {
        Vec centre = new Vec(500, 100, 0);
        body.inSun = true;

        // Inside the planet: shaded.
        body.head = new Spot("test_space", centre.x(), centre.y(), centre.z());
        assertHeated(false);

        // Past the planet along the sun: heated.
        Vec behind = centre.minus(PlaceExposure.NOON_SUN.times(100));
        body.head = new Spot("test_space", behind.x() + 11, behind.y(), behind.z());
        assertHeated(true);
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
                UNKNOWN_AIR,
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

    /** A non-floating place with thin air and a warm shade: no air to hold heat, but shade is not cold. */
    private static PlaceSheet ground() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "test:ground",
                "name",
                "terrain",
                "weather",
                unknown,
                known(1_000),
                new Fact.Unknown<>("?"),
                known(293),
                unknown,
                known(1_361),
                unknown,
                unknown,
                false,
                List.of());
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    /** Eternal night ground place: never in the sun, even at world noon. */
    @Test
    void eternalNightGroundPlaceGivesNoSunHeatAtWorldNoon() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet night = new PlaceSheet(
                "test:night",
                "name",
                "terrain",
                "weather",
                unknown,
                known(0),
                UNKNOWN_AIR,
                known(293),
                known(293),
                known(1_361),
                unknown,
                unknown,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(FixedSky.NIGHT));
        Places nights = Places.withoutOwners(() -> new PlaceCatalog(List.of(night), List.of()));
        PlaceExposure exposure = new PlaceExposure(nights, SettledAir.of(nights));
        FakeBody body = new FakeBody(new Spot("test_night", 0, 0, 0));
        body.inSun = true;
        body.night = false;

        assertThat(exposure.of(body).strength(Danger.HEAT)).isZero();
        assertThat(exposure.worst(night).strength(Danger.HEAT)).isZero();
        // Without a fixed sky the same place would heat by day; that proves the place is found.
        PlaceSheet noFixedSky = new PlaceSheet(
                "test:night",
                "name",
                "terrain",
                "weather",
                unknown,
                known(0),
                UNKNOWN_AIR,
                known(293),
                known(293),
                known(1_361),
                unknown,
                unknown,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        Places plain = Places.withoutOwners(() -> new PlaceCatalog(List.of(noFixedSky), List.of()));
        PlaceExposure plainExposure = new PlaceExposure(plain, SettledAir.of(plain));
        body.night = false;
        assertThat(plainExposure.of(body).strength(Danger.HEAT)).isPositive();
    }

    /** Eternal day ground place: always in the sun, even at world midnight. */
    @Test
    void eternalDayGroundPlaceGivesSunHeatAtWorldMidnight() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet day = new PlaceSheet(
                "test:day",
                "name",
                "terrain",
                "weather",
                unknown,
                known(0),
                UNKNOWN_AIR,
                known(293),
                known(293),
                known(1_361),
                unknown,
                unknown,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(FixedSky.DAY));
        Places days = Places.withoutOwners(() -> new PlaceCatalog(List.of(day), List.of()));
        PlaceExposure exposure = new PlaceExposure(days, SettledAir.of(days));
        FakeBody body = new FakeBody(new Spot("test_day", 0, 0, 0));
        body.inSun = true;
        body.night = true;

        assertThat(exposure.of(body).strength(Danger.HEAT)).isPositive();
        assertThat(exposure.worst(day).strength(Danger.HEAT)).isPositive();
    }

    /** Eternal day without air: shade can be colder than the sun, and worst() reports the shade's cold. */
    @Test
    void eternalDayWithoutAirReportsShadeColdInWorst() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet day = new PlaceSheet(
                "test:day_cold_shade",
                "name",
                "terrain",
                "weather",
                unknown,
                known(0),
                UNKNOWN_AIR,
                known(100),
                known(293),
                known(1_361),
                unknown,
                unknown,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(FixedSky.DAY));
        Places days = Places.withoutOwners(() -> new PlaceCatalog(List.of(day), List.of()));
        PlaceExposure exposure = new PlaceExposure(days, SettledAir.of(days));
        FakeBody body = new FakeBody(new Spot("test_day_cold_shade", 0, 0, 0));
        body.inSun = true;
        body.night = true;

        // In the sun: heat. In the shade: cold. worst() takes both.
        assertThat(exposure.of(body).strength(Danger.HEAT)).isPositive();
        assertThat(exposure.worst(day).strength(Danger.COLD)).isPositive();
    }

    @Test
    void coldWaterOnFloatingSunlitPlaceGivesFullCold() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        // Pressure close to zero: noPressure is true, so lit() is called and would set cold to 0.
        // Cold water re-applies it after lit(), so the result is still full cold.
        PlaceSheet coldFloating = new PlaceSheet(
                "test:cold_float",
                "name",
                PlaceSheet.NO_TERRAIN,
                "weather",
                unknown,
                known(1000),
                UNKNOWN_AIR,
                known(116.15),
                unknown,
                known(10_000),
                unknown,
                unknown,
                true,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT);

        Places coldPlaces = Places.withoutOwners(() -> new PlaceCatalog(List.of(coldFloating), List.of()));
        PlaceExposure coldExposure = new PlaceExposure(coldPlaces, SettledAir.of(coldPlaces));
        FakePlaceSettings settings = new FakePlaceSettings();
        settings.coldWater = true;
        settings.speed(Danger.COLD, 1);
        coldExposure.useSettings(settings);

        body.head = new Spot("test_cold_float", 0, 0, 0);
        body.feetInWater = true;
        body.inSun = true;

        assertThat(coldExposure.of(body).strength(Danger.COLD)).isEqualTo(1);
    }

    @Test
    void coldWaterThroughTheRealSettingTurnsColdWaterOn() {
        // One place whose own air gives no cold (breathable-ish, normal pressure, not a realm),
        // so any cold comes only from cold water; its coldest is below 0 C so cold water can bite.
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet coldPlace = new PlaceSheet(
                "test:cold",
                "name",
                PlaceSheet.NO_TERRAIN,
                "weather",
                unknown,
                known(101_325),
                UNKNOWN_AIR,
                known(100),
                unknown,
                unknown,
                unknown,
                unknown,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT);
        Places coldPlaces = Places.withoutOwners(() -> new PlaceCatalog(List.of(coldPlace), List.of()));
        PlaceExposure coldExposure = new PlaceExposure(coldPlaces, SettledAir.of(coldPlaces));
        // Cold water only bites when the Cold danger is on too (coldWaterOn needs speed(COLD) > 0),
        // so the Cold danger stays on throughout; only cold-water is toggled.
        RealPlaceSettings real = new RealPlaceSettings();
        real.stored.put("multiversaltale:cold-danger", true);
        coldExposure.useSettings(real.settings);

        body.head = new Spot("test_cold", 0, 0, 0);
        body.feetInWater = true;
        body.inSun = true;

        // Cold water off: the fluid under the feet is never read and no cold comes from water.
        body.feetInWaterReads = 0;
        assertThat(coldExposure.of(body).strength(Danger.COLD)).isZero();
        assertThat(body.feetInWaterReads).isZero();

        // Cold water on: the water is the strongest cold.
        real.stored.put("multiversaltale:cold-water", true);
        assertThat(coldExposure.of(body).strength(Danger.COLD)).isEqualTo(1);
    }

    @Test
    void coldWaterSettingOffGivesNoColdWater() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet coldFloating = new PlaceSheet(
                "test:cold_float",
                "name",
                PlaceSheet.NO_TERRAIN,
                "weather",
                unknown,
                known(101_325),
                UNKNOWN_AIR,
                known(116.15),
                unknown,
                known(1361),
                unknown,
                unknown,
                true,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT);

        Places coldPlaces = Places.withoutOwners(() -> new PlaceCatalog(List.of(coldFloating), List.of()));
        PlaceExposure coldExposure = new PlaceExposure(coldPlaces, SettledAir.of(coldPlaces));
        FakePlaceSettings settings = new FakePlaceSettings();
        settings.coldWater = false;
        settings.speed(Danger.COLD, 1);
        coldExposure.useSettings(settings);

        body.head = new Spot("test_cold_float", 0, 0, 0);
        body.feetInWater = true;
        body.inSun = true;

        // Floating place with unknown air: lit() runs, but cold water is off, so no cold.
        // The fluid under the feet is never read when cold water is off.
        body.feetInWaterReads = 0;
        assertThat(coldExposure.of(body).strength(Danger.COLD)).isZero();
        assertThat(body.feetInWaterReads).isZero();
    }

    @Test
    void coldSwitchedOffNeverReadsFeetInWater() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet coldFloating = new PlaceSheet(
                "test:cold_float",
                "name",
                PlaceSheet.NO_TERRAIN,
                "weather",
                unknown,
                known(101_325),
                UNKNOWN_AIR,
                known(116.15),
                unknown,
                known(1361),
                unknown,
                unknown,
                true,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT);

        Places coldPlaces = Places.withoutOwners(() -> new PlaceCatalog(List.of(coldFloating), List.of()));
        PlaceExposure coldExposure = new PlaceExposure(coldPlaces, SettledAir.of(coldPlaces));
        FakePlaceSettings settings = new FakePlaceSettings();
        settings.coldWater = true;
        settings.speed(Danger.COLD, 0);
        coldExposure.useSettings(settings);

        body.head = new Spot("test_cold_float", 0, 0, 0);
        body.feetInWater = true;
        body.inSun = true;

        // Cold is off: coldWaterOn() is false, so the fluid under the feet is never read.
        body.feetInWaterReads = 0;
        assertThat(coldExposure.of(body).strength(Danger.COLD)).isZero();
        assertThat(body.feetInWaterReads).isZero();
    }

    @Test
    void settingsNotSetYetDoesNotFail() {
        body.head = new Spot("test_space", 0, 0, 0);
        body.feetInWater = true;

        // No settings wired: coldWaterOn() returns false, no fluid read, no failure.
        assertThat(exposure.of(body).strength(Danger.COLD)).isZero();
    }

    @Test
    void suitProtectsFromColdWaterAsFromOtherCold() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet coldPlace = new PlaceSheet(
                "test:cold",
                "name",
                "none",
                "weather",
                unknown,
                known(101_325),
                UNKNOWN_AIR,
                known(116.15),
                unknown,
                unknown,
                unknown,
                unknown,
                false,
                List.<Body>of(),
                Map.<String, String>of(),
                unknown,
                List.<PlanetWeather>of(),
                Starlight.DEFAULT);

        Places coldPlaces = Places.withoutOwners(() -> new PlaceCatalog(List.of(coldPlace), List.of()));
        PlaceExposure coldExposure = new PlaceExposure(coldPlaces, SettledAir.of(coldPlaces));
        FakePlaceSettings settings = new FakePlaceSettings();
        settings.coldWater = true;
        settings.speed(Danger.COLD, 1);
        coldExposure.useSettings(settings);

        body.head = new Spot("test_cold", 0, 0, 0);
        body.feetInWater = true;

        Exposure wet = coldExposure.of(body);
        assertThat(wet.strength(Danger.COLD)).isEqualTo(1);

        // A full suit stops cold exactly as it stops other cold.
        Suit basic = Suit.basic(Suit.BASIC_GAS);
        assertThat(wet.factors(danger -> Rating.NORMAL, basic, danger -> 1).get(Danger.COLD))
                .isZero();
    }

    @Test
    void aFullRoomGivesNoColdFromWater() {
        airlessBody.head = INSIDE;
        fullRoom();
        roomSettings.coldWater = true;
        roomSettings.speed(Danger.COLD, 1);
        airlessExposure.useSettings(roomSettings);
        airlessBody.feetInWater = true;

        // The room holds air, so keptOut is true and cold water is skipped.
        assertThat(airlessRooms.around(INSIDE)).isEqualTo(RoomAir.FULL);
        Exposure wet = airlessExposure.of(airlessBody);
        assertThat(wet.strength(Danger.AIR)).isZero();
        assertThat(wet.strength(Danger.COLD)).isZero();

        // Without water the same full room is still warm and breathable.
        airlessBody.feetInWater = false;
        Exposure dry = airlessExposure.of(airlessBody);
        assertThat(dry.strength(Danger.AIR)).isZero();
        assertThat(dry.strength(Danger.COLD)).isZero();

        // Both dry and wet are zero because the room's own air keeps its own temperature.
        assertThat(wet.strength(Danger.COLD)).isEqualTo(dry.strength(Danger.COLD));
    }

    @Test
    void theFullRoomsSpotGivesFullColdWithoutTheRoom() {
        airlessBody.head = INSIDE;
        roomSettings.coldWater = true;
        roomSettings.speed(Danger.COLD, 1);
        airlessExposure.useSettings(roomSettings);
        airlessBody.feetInWater = true;

        // A newly seen player on an airless place is given the arrival grace first, as for the place's other cold.
        assertThat(airlessExposure.of(airlessBody).strength(Danger.COLD)).isZero();
        // Asked again within the grace, or the player would count as having been away.
        clock.now = clock.now.plusSeconds(6);
        airlessExposure.of(airlessBody);
        clock.now = clock.now.plusSeconds(5);
        assertThat(airlessExposure.of(airlessBody).strength(Danger.COLD)).isEqualTo(1);

        // Out of the water, only the place's own weaker cold is left.
        airlessBody.feetInWater = false;
        assertThat(airlessExposure.of(airlessBody).strength(Danger.COLD)).isStrictlyBetween(0.0, 1.0);
    }

    @Test
    void theSameSpotWithoutTheRoomGivesFullCold() {
        breathableBody.head = INSIDE_BREATHABLE;
        roomSettings.coldWater = true;
        roomSettings.speed(Danger.COLD, 1);
        breathableExposure.useSettings(roomSettings);
        breathableBody.feetInWater = true;

        // Breathable air: keptOut is false whatever the arrival, no room, the place's coldest is below 0 C,
        // so cold water is full cold.
        assertThat(breathableExposure.of(breathableBody).strength(Danger.COLD)).isEqualTo(1);
    }

    @Test
    void aRoomStillBeingSearchedGivesColdWaterOnBreathableAir() {
        breathableBody.head = INSIDE_BREATHABLE;
        breathableRooms.load("test_cold_breathable", MACHINE, new SavedRoom(true, true, Optional.empty()), false);
        // Not searched yet: RoomAir.UNSURE, but the air is breathable so keptOut returns false.
        roomSettings.coldWater = true;
        roomSettings.speed(Danger.COLD, 1);
        breathableExposure.useSettings(roomSettings);
        breathableBody.feetInWater = true;

        assertThat(breathableExposure.of(breathableBody).strength(Danger.COLD)).isEqualTo(1);
    }

    @Test
    void aPlayerWhoJustArrivedGetsColdWaterOnBreathableAir() {
        breathableBody.head = INSIDE_BREATHABLE;
        arrivals.justArrived(breathableBody.player(), "test_cold_breathable");
        roomSettings.coldWater = true;
        roomSettings.speed(Danger.COLD, 1);
        breathableExposure.useSettings(roomSettings);
        breathableBody.feetInWater = true;

        assertThat(breathableExposure.of(breathableBody).strength(Danger.COLD)).isEqualTo(1);
    }

    @Test
    void aPlayerWaitingAtABedGetsColdWaterOnBreathableAir() {
        breathableBody.head = INSIDE_BREATHABLE;
        arrivals.wokeAtBed(breathableBody.player(), INSIDE_BREATHABLE);
        roomSettings.coldWater = true;
        roomSettings.speed(Danger.COLD, 1);
        breathableExposure.useSettings(roomSettings);
        breathableBody.feetInWater = true;

        assertThat(breathableExposure.of(breathableBody).strength(Danger.COLD)).isEqualTo(1);
    }

    private static PlaceSheet coldBreathable() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        Map<String, Double> air = Map.of("O2", 0.21);
        return new PlaceSheet(
                "test:cold_breathable",
                "name",
                "none",
                "weather",
                unknown,
                known(101_325),
                known(air),
                known(200),
                known(200),
                known(1361),
                unknown,
                unknown,
                false,
                List.<Body>of(),
                Map.<String, String>of());
    }

    /** Coldest below 0 C, but its air cannot be breathed: rooms search it and can fill it. */
    private static PlaceSheet coldAirless() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        Map<String, Double> air = Map.of("CO2", 1.0);
        return new PlaceSheet(
                "test:cold_airless",
                "name",
                "none",
                "weather",
                unknown,
                known(101_325),
                known(air),
                known(200),
                known(200),
                known(1361),
                unknown,
                unknown,
                false,
                List.<Body>of(),
                Map.<String, String>of());
    }

    private void fullRoom() {
        airlessRooms.load("test_cold_airless", MACHINE, SavedRoom.NEW, false);
        seconds(12);
    }

    private void seconds(int seconds) {
        for (int s = 0; s < seconds; s++) {
            for (int tick = 0; tick < 20; tick++) {
                clock.now = clock.now.plusMillis(50);
                airlessRooms.tick("test_cold_airless", blocks);
            }
        }
    }

    /** Solid blocks everywhere except the machine's cell: a closed room around INSIDE. */
    static final class ClosedBlocks implements AirBlocks {

        @Override
        public int rules() {
            return 0;
        }

        @Override
        public int changes(Area area) {
            return 0;
        }

        @Override
        public BlockShape shape(Cell cell) {
            return cell.equals(MACHINE) || cell.x() > 40 ? BlockShape.EMPTY : BlockShape.FULL;
        }

        @Override
        public boolean openToSky(Cell cell) {
            return false;
        }
    }
}
