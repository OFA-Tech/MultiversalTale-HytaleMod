package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.IntPredicate;
import net.ofatech.multiversaltale.application.room.FakeBlocks;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.Hits;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.LinkChoice;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Movers.Rule;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.Purse;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayouts;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck.Outcome;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.domain.result.Result;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayers;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.Lang;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonStationStore;
import net.ofatech.sciencecore.domain.science.Unit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** MT-520 step 2: making a station into a micro-planet and undoing it, saved on the station. Only tests call it. */
class StationMicroPlanetTest {

    private static final String OPEN = "multiversaltale_open_space";
    private static final Spot MIDDLE = new Spot(OPEN, 1024, 120, 0);
    private static final Cell MACHINE = new Cell(1024, 99, 0);
    private static final Vec STILL = new Vec(1.5, 0, -2);
    private static final String ADMIN = "ofatech.multiversaltale.admin";
    private static final LocalDateTime START = LocalDateTime.of(2026, 1, 1, 0, 0);

    /** Distances from the Sun, km, as the shipped sheets give them. */
    private static final double MERCURY_KM = 57_909_000;

    private static final double VENUS_KM = 108_210_000;
    private static final double EARTH_KM = 149_598_000;
    private static final double MARS_KM = 227_956_000;

    /** Offered lanes, midway between neighbouring planets. */
    private static final String LANE_MERCURY_VENUS = "multiversaltale:mercury-multiversaltale:venus";

    private static final double LANE_MERCURY_VENUS_KM = (MERCURY_KM + VENUS_KM) / 2;
    private static final String LANE_VENUS_EARTH = "multiversaltale:venus-multiversaltale:earth";
    private static final double LANE_VENUS_EARTH_KM = (VENUS_KM + EARTH_KM) / 2;
    private static final String LANE_EARTH_MARS = "multiversaltale:earth-multiversaltale:mars";
    private static final double LANE_EARTH_MARS_KM = (EARTH_KM + MARS_KM) / 2;

    @TempDir
    private Path folder;

    private final PlayerId ana = PlayerId.of(UUID.randomUUID());
    private final PlayerId bo = PlayerId.of(UUID.randomUUID());
    private final PlayerId admin = PlayerId.of(UUID.randomUUID());
    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeBlocks blocks = new FakeBlocks();
    private final RecordingLog log = new RecordingLog();
    private final StationsTest.Claims claims = new StationsTest.Claims();
    private final net.ofatech.multiversaltale.domain.ports.event.EventPublisher events =
            new net.ofatech.multiversaltale.domain.ports.event.EventPublisher() {
                @Override
                public <E extends net.ofatech.multiversaltale.domain.event.DomainEvent> E publish(E event) {
                    return event;
                }
            };
    private boolean allowed = true;

    private Places places;
    private Rooms rooms;
    private FakeWorldClocks clocks;
    private Path file;

    @BeforeEach
    void start() {
        blocks.room(new Cell(1023, 99, -1), new Cell(1025, 101, 1));
        places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space()), sky(), List.of()));
        rooms = new Rooms(places, clock, Runnable::run);
        rooms.start(settings, log);
        clocks = new FakeWorldClocks();
        clocks.main = START;
        // One game day is one day of real time, so 23 h is 23/24 of a day and 25 h is 25/24.
        clocks.mainDaySeconds = 86_400;
        file = folder.resolve("stations.json");
    }

    /** A miniature solar system: the Sun and the four inner planets, each with an orbit. */
    private static List<SkyBody> sky() {
        Fact<Double> unknown = new Fact.Unknown<>("");
        return List.of(
                body(Positions.SUN, unknown, unknown, Optional.empty()),
                body(
                        "multiversaltale:mercury",
                        known(2440.5),
                        known(0.034),
                        Optional.of(orbit(Positions.SUN, MERCURY_KM, 87.969))),
                body(
                        "multiversaltale:venus",
                        known(6051.8),
                        known(177.36),
                        Optional.of(orbit(Positions.SUN, VENUS_KM, 224.701))),
                body(
                        "multiversaltale:earth",
                        known(6378.1),
                        known(23.44),
                        Optional.of(orbit(Positions.SUN, EARTH_KM, 365.256))),
                body(
                        "multiversaltale:mars",
                        known(3396.2),
                        known(25.19),
                        Optional.of(orbit(Positions.SUN, MARS_KM, 686.98))));
    }

    private static SkyBody body(String id, Fact<Double> radius, Fact<Double> tilt, Optional<Orbit> orbit) {
        return new SkyBody(
                id, id, radius, tilt, orbit, Optional.empty(), Map.of(), SkyBody.Surface.UNKNOWN, Optional.empty());
    }

    private static Orbit orbit(String around, double distanceKm, double periodDays) {
        return new Orbit(around, known(distanceKm), known(periodDays), known(0.0), false);
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    private Station station() {
        return new Station(
                "s",
                0,
                "Home",
                ana,
                Set.of(),
                Station.State.OPEN,
                "claim",
                "",
                Optional.of(STILL),
                false,
                Optional.empty());
    }

    private Stations stations(StationStore store, StationHits hits) {
        return stations(store, hits, areas());
    }

    private Stations stations(StationStore store, StationHits hits, SpaceAreas areas) {
        Stations s = new Stations(
                store,
                null,
                null,
                places,
                null,
                (player, permission) -> permission.equals(ADMIN) ? player.equals(admin) : allowed,
                log,
                events,
                areas,
                rooms);
        s.use(player -> false, settings, claims, hits);
        return s;
    }

    /** Searches the machine's room so its air is known: 27 blocks at the station's spot. */
    private void knownAir() {
        rooms.load(OPEN, MACHINE, SavedRoom.NEW, false);
        for (int tick = 0; tick < 12 * 20; tick++) {
            clock.now = clock.now.plusMillis(50);
            rooms.tick(OPEN, blocks);
        }
        assertThat(rooms.stationAir(MIDDLE)).hasValue(27);
    }

    /** Counts the air of the station whose middle is this spot, anywhere on the grid. */
    private void knownAirAt(Spot middle) {
        Cell c = new Cell((int) Math.floor(middle.x()), 99, (int) Math.floor(middle.z()));
        blocks.room(new Cell(c.x() - 1, 99, c.z() - 1), new Cell(c.x() + 1, 101, c.z() + 1));
        rooms.load(OPEN, c, SavedRoom.NEW, false);
        for (int tick = 0; tick < 12 * 20; tick++) {
            clock.now = clock.now.plusMillis(50);
            rooms.tick(OPEN, blocks);
        }
        assertThat(rooms.stationAir(middle)).hasValue(27);
    }

    /** A SpaceAreas built over the test's miniature solar system, with the sky turned on. */
    private SpaceAreas areas() {
        SpaceAreas areas = new SpaceAreas(places, null, FAKE_LAYOUTS, clocks, log);
        areas.build(Optional.of(new SkyRules(Month.REAL, true, OptionalInt.empty(), EclipseRate.REAL)));
        return areas;
    }

    /** With room for every planet, so that stations can follow them. */
    private SpaceAreas roomyAreas() {
        SpaceAreas areas = new SpaceAreas(places, null, layouts(1e9), clocks, log);
        areas.build(Optional.of(new SkyRules(Month.REAL, true, OptionalInt.empty(), EclipseRate.REAL)));
        return areas;
    }

    private static final SpaceLayouts FAKE_LAYOUTS = layouts(0);

    /** @param room for each area; with none, no planet has an area a station could go with */
    private static SpaceLayouts layouts(double room) {
        return (world, space) -> new SpaceLayout() {
            @Override
            public Optional<SpaceLayout.Block> block(String area, Vec local) {
                return Optional.empty();
            }

            @Override
            public Optional<SpaceLayout.Local> local(SpaceLayout.Block block) {
                return Optional.empty();
            }

            @Override
            public double room(String area) {
                return room;
            }

            @Override
            public boolean free(double x, double z, double radius) {
                return true;
            }
        };
    }

    private String refused(Result<Station> result) {
        assertThat(result.isFailure()).isTrue();
        return result.error().code();
    }

    private static PlaceSheet space() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                Stations.OPEN_SPACE,
                "name",
                "none",
                "weather",
                unknown,
                unknown,
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                true,
                List.of());
    }

    @Test
    void noOpenSpacePlaceRefusesMake() throws IOException {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Places noSpace = Places.withoutOwners(() -> new PlaceCatalog(List.of(), List.of()));
        Stations s = new Stations(
                store,
                null,
                null,
                noSpace,
                null,
                (player, permission) -> permission.equals(ADMIN) ? player.equals(admin) : allowed,
                log,
                null,
                null,
                rooms);
        s.use(player -> false, settings, claims, null);

        // No open space place at all: make cannot look the air up.
        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.UnknownAir");
        assertThat(store.all().getFirst().microPlanet()).isFalse();
    }

    @Test
    void unknownAirRefusesMake() throws IOException {
        settings.microPlanetAir = 27;
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        String before = Files.readString(file);
        Stations s = stations(store, null);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.UnknownAir");
        assertThat(store.all().getFirst().microPlanet()).isFalse();
        assertThat(Files.readString(file)).isEqualTo(before);
    }

    @Test
    void exactlyTheThresholdMakesIt() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);

        Result<Station> made = s.make(ana, "s", LANE_MERCURY_VENUS);
        assertThat(made.isSuccess()).isTrue();
        assertThat(made.value().microPlanet()).isTrue();
        assertThat(store.all().getFirst().microPlanet()).isTrue();
    }

    @Test
    void oneBelowTheThresholdRefusesMake() {
        settings.microPlanetAir = 28;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.NotEnoughAir");
        assertThat(store.all().getFirst().microPlanet()).isFalse();
    }

    @Test
    void makingItTwiceIsRefused() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);

        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Already");
        assertThat(store.all()).extracting(Station::microPlanet).containsExactly(true);
    }

    @Test
    void undoWhenNoneIsRefused() {
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);

        assertThat(refused(s.undo(ana, "s"))).isEqualTo("Station.None");
    }

    @Test
    void onlyTheOwnerOrAnAdminMakesAndUndoes() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);

        assertThat(refused(s.make(bo, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.NotYours");
        assertThat(s.make(admin, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        assertThat(refused(s.undo(bo, "s"))).isEqualTo("Station.NotYours");
        assertThat(s.undo(admin, "s").isSuccess()).isTrue();
        assertThat(store.all().getFirst().microPlanet()).isFalse();
    }

    @Test
    void aHitClosingTheStationRefusesMake() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        double now = now();
        Stations s = stationsWithHits(store, now - 1, now + 1);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Locked");
        assertThat(store.all().getFirst().microPlanet()).isFalse();
    }

    @Test
    void anAnnouncedHitIn23HoursRefusesMake() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        double now = now();
        Stations s = stationsWithHits(store, now + 23.0 / 24, now + 2);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Locked");
    }

    @Test
    void anAnnouncedHitIn25HoursStillMakesIt() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        double now = now();
        Stations s = stationsWithHits(store, now + 25.0 / 24, now + 2);

        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        assertThat(store.all().getFirst().microPlanet()).isTrue();
    }

    @Test
    void aFailedSaveLeavesMemoryAndFileUnchanged() throws IOException {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        String before = Files.readString(file);
        Path inTheWay = file.resolveSibling("stations.json.tmp");
        Files.createDirectory(inTheWay);
        Stations s = stations(store, null);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.NotSaved");
        assertThat(store.all().getFirst().microPlanet()).isFalse();
        assertThat(Files.readString(file)).isEqualTo(before);
    }

    @Test
    void aMicroPlanetStaysSavedAfterARestart() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations first = stations(store, null);
        assertThat(first.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();

        JsonStationStore again = new JsonStationStore(folder, log);
        assertThat(again.all()).extracting(Station::microPlanet).containsExactly(true);
        Stations second = stations(again, null);
        assertThat(refused(second.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Already");
        assertThat(second.undo(ana, "s").isSuccess()).isTrue();
    }

    @Test
    void anOldStationFileLoadsAsNotAMicroPlanet() throws IOException {
        String owner = ana.value().toString();
        Files.writeString(file, """
                { "version": 1, "nextSpot": 1, "names": {}, "hits": {},
                  "stations": [ { "id": "s", "spot": 0, "name": "Home", "owner": "%s", "members": [],
                    "state": "OPEN", "claim": "claim", "link": "" } ] }
                """.formatted(owner));
        JsonStationStore store = new JsonStationStore(folder, log);
        assertThat(store.readable()).isTrue();
        assertThat(store.all()).extracting(Station::microPlanet).containsExactly(false);

        assertThat(store.save(store.all().getFirst().withMicroPlanet(true))).isTrue();
        assertThat(new JsonStationStore(folder, log).all())
                .extracting(Station::microPlanet)
                .containsExactly(true);
    }

    @Test
    void aStationRemovedWhileItIsAMicroPlanetIsUnknown() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        assertThat(store.remove("s")).isTrue();

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Unknown");
        assertThat(refused(s.undo(ana, "s"))).isEqualTo("Station.Unknown");
    }

    @Test
    void twoCallsAtOnceFromTwoThreadsMakeItOnce() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Result<Station>> results = Collections.synchronizedList(new ArrayList<>());
        try {
            CountDownLatch latch = new CountDownLatch(2);
            Runnable call = () -> {
                try {
                    results.add(s.make(ana, "s", LANE_MERCURY_VENUS));
                } finally {
                    latch.countDown();
                }
            };
            pool.execute(call);
            pool.execute(call);
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } finally {
            pool.shutdownNow();
        }

        assertThat(results).hasSize(2);
        long successes = results.stream().filter(Result::isSuccess).count();
        assertThat(successes).isEqualTo(1);
        assertThat(results)
                .noneMatch(
                        result -> result.isFailure() && !result.error().code().equals("Station.Already"));
        assertThat(store.all()).extracting(Station::microPlanet).containsExactly(true);
    }

    @Test
    void anUnreadableStationsFileRefusesMake() throws IOException {
        Files.writeString(file, "{ not json");
        JsonStationStore store = new JsonStationStore(folder, log);
        assertThat(store.readable()).isFalse();
        Stations s = stations(store, null);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Unreadable");
    }

    @Test
    void missingClaimsRefuseMake() {
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);
        s.use(player -> false, settings, null, null);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Claims");
    }

    @Test
    void notWorkingClaimsRefuseMake() {
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);
        claims.working = false;

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Claims");
    }

    @Test
    void aLaneThatIsNotOfferedRefusesMake() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);

        assertThat(refused(s.make(ana, "s", "multiversaltale:no-such-lane"))).isEqualTo("Station.NoSuchLane");
        assertThat(store.all().getFirst().microPlanet()).isFalse();
    }

    @Test
    void aTakenLaneRefusesMake() {
        settings.microPlanetAir = 27;
        knownAir();
        Spot otherMiddle = new Spot(OPEN, StationGrid.x(1), 120, StationGrid.z(1));
        knownAirAt(otherMiddle);
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        store.save(new Station(
                "o",
                1,
                "Other",
                bo,
                Set.of(),
                Station.State.OPEN,
                "claim",
                "",
                Optional.empty(),
                false,
                Optional.empty()));
        Stations s = stations(store, null);

        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        assertThat(refused(s.make(bo, "o", LANE_MERCURY_VENUS))).isEqualTo("Station.LaneTaken");
        assertThat(store.all()).filteredOn(Station::microPlanet).hasSize(1);
    }

    @Test
    void concurrentPicksOfTheSameLaneLetOnlyOneThrough() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        store.save(other());
        knownAirAt(new Spot(OPEN, StationGrid.x(1), 120, StationGrid.z(1)));
        Stations s = stations(store, null);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Result<Station>> results = Collections.synchronizedList(new ArrayList<>());
        try {
            CountDownLatch latch = new CountDownLatch(2);
            java.util.function.BiConsumer<PlayerId, String> call = (who, id) -> pool.execute(() -> {
                try {
                    results.add(s.make(who, id, LANE_MERCURY_VENUS));
                } finally {
                    latch.countDown();
                }
            });
            call.accept(ana, "s");
            call.accept(bo, "o");
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } finally {
            pool.shutdownNow();
        }

        assertThat(results).hasSize(2);
        long successes = results.stream().filter(Result::isSuccess).count();
        assertThat(successes).isEqualTo(1);
        assertThat(results)
                .noneMatch(
                        result -> result.isFailure() && !result.error().code().equals("Station.LaneTaken"));
        assertThat(store.all()).filteredOn(Station::microPlanet).hasSize(1);
    }

    @Test
    void makeClearsTheOldLinkAndStillSpot() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(new Station(
                "s",
                0,
                "Home",
                ana,
                Set.of(),
                Station.State.OPEN,
                "claim",
                "multiversaltale:earth",
                Optional.of(STILL),
                false,
                Optional.empty()));
        Stations s = stations(store, null);

        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        Station made = store.all().getFirst();
        assertThat(made.microPlanet()).isTrue();
        assertThat(made.link()).isEmpty();
        assertThat(made.still()).isEmpty();
        assertThat(made.lane()).hasValue(LANE_MERCURY_VENUS);
    }

    @Test
    void makeIsRefusedDuringAHitAndTheDayBeforeOne() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station()); // standing still at STILL, not a micro-planet yet
        double now = now();
        Stations s = stationsWithHits(store, now - 1, now + 1);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Locked");
        assertThat(store.all().getFirst().microPlanet()).isFalse();

        JsonStationStore other = new JsonStationStore(folder, log);
        other.save(station());
        Stations s2 = stationsWithHits(other, now + 23.0 / 24, now + 2);

        assertThat(refused(s2.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.Locked");
    }

    @Test
    void undoRefusesWhenThePositionIsUnknown() throws IOException {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations first = stations(store, null, areas());
        assertThat(first.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();

        // A restart without open space: nobody knows where the lane is, so undo changes nothing.
        Stations second = stations(store, null, null);
        assertThat(refused(second.undo(ana, "s"))).isEqualTo("Station.Unavailable");
        assertThat(store.all().getFirst().microPlanet()).isTrue();
        assertThat(store.all().getFirst().lane()).hasValue(LANE_MERCURY_VENUS);
        assertThat(store.all().getFirst().link()).isEmpty();
        assertThat(store.all().getFirst().still()).isEmpty();
    }

    @Test
    void aClosedStationKeepsNoLane() {
        settings.microPlanetAir = 27;
        knownAir();
        Spot otherMiddle = new Spot(OPEN, StationGrid.x(1), 120, StationGrid.z(1));
        knownAirAt(otherMiddle);
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        store.save(new Station(
                "o",
                1,
                "Other",
                bo,
                Set.of(),
                Station.State.OPEN,
                "claim",
                "",
                Optional.empty(),
                false,
                Optional.empty()));
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);

        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        assertThat(s.close(ana, "s").isSuccess()).isTrue();

        // Closed: the lane is free again.
        assertThat(s.make(bo, "o", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        assertThat(store.all()).filteredOn(Station::microPlanet).hasSize(2);
    }

    @Test
    void aMicroPlanetMayNotTakeANewLink() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        StationHits hits = new StationHits(s, null, places, clocks, null, null, (player, key) -> key, log);
        hits.use(() -> true);
        StationLinks links = new StationLinks(s, areas, hits, places, clocks);

        assertThat(refused(links.follow(ana, "s", "multiversaltale:venus"))).isEqualTo("Station.MicroPlanet");
    }

    @Test
    void positionMovesWithTheClockAndReturnsAfterOnePeriod() {
        SpaceAreas areas = areas();
        OpenSpace space = areas.space().orElseThrow();
        double now = SkyModel.days(START);
        double au = LANE_MERCURY_VENUS_KM / Unit.ASTRONOMICAL_UNIT.to(Unit.KILOMETRE, 1);
        double period = 365.256 * Math.pow(au, 1.5);

        Vec first = space.lanePosition(LANE_MERCURY_VENUS_KM, now).orElseThrow();
        Vec quarter =
                space.lanePosition(LANE_MERCURY_VENUS_KM, now + period / 4).orElseThrow();
        assertThat(quarter.minus(first).length()).isGreaterThan(1.0); // it moves
        Vec back = space.lanePosition(LANE_MERCURY_VENUS_KM, now + period).orElseThrow();
        assertThat(back.minus(first).length()).isLessThan(1e-6); // returns after one period
    }

    @Test
    void sunlightIsHotterInAnInnerLaneAndColderInAnOuterLane() {
        SpaceAreas areas = areas();
        OpenSpace space = areas.space().orElseThrow();
        double now = SkyModel.days(START);
        Vec inner = space.lanePosition(LANE_MERCURY_VENUS_KM, now).orElseThrow();
        Vec outer = space.lanePosition(LANE_EARTH_MARS_KM, now).orElseThrow();

        assertThat(space.sunlight(OpenSpace.DEEP, inner, now))
                .isGreaterThan(space.sunlight(OpenSpace.DEEP, outer, now));
    }

    /** Makes "s" a micro-planet, changes the sheets, then checks undo leaves it where its saved distance puts it. */
    private void undoneAtTheSavedDistanceAfter(String lane, double km, List<SkyBody> changed) {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        assertThat(stations(store, null).make(ana, "s", lane).isSuccess()).isTrue();

        places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space()), changed, List.of()));
        SpaceAreas areas = areas();
        assertThat(areas.space().orElseThrow().laneDistance(lane)).isEmpty();
        JsonStationStore again = new JsonStationStore(folder, log);
        assertThat(stations(again, null, areas).undo(ana, "s").isSuccess()).isTrue();
        assertThat(again.all().getFirst().still())
                .isEqualTo(areas.space().orElseThrow().lanePosition(km, now()));
        assertThat(again.all().getFirst().laneKm()).isEmpty();
    }

    @Test
    void aSavedLaneIsKeptWhenItsPlanetSheetIsRemoved() {
        List<SkyBody> noVenus = sky().stream()
                .filter(body -> !body.id().equals("multiversaltale:venus"))
                .toList();
        undoneAtTheSavedDistanceAfter(LANE_MERCURY_VENUS, LANE_MERCURY_VENUS_KM, noVenus);
    }

    @Test
    void aSavedLaneIsKeptWhenAPlanetIsAddedBetweenItsTwo() {
        List<SkyBody> more = new ArrayList<>(sky());
        Fact<Double> unknown = new Fact.Unknown<>("");
        more.add(body("test:new", unknown, unknown, Optional.of(orbit(Positions.SUN, 1.7e8, 400))));
        undoneAtTheSavedDistanceAfter(LANE_EARTH_MARS, LANE_EARTH_MARS_KM, more);
    }

    @Test
    void aLaneOnTopOfAMicroPlanetIsTakenUnderAnyName() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        store.save(new Station(
                "o",
                1,
                "Other",
                bo,
                Set.of(),
                Station.State.OPEN,
                "claim",
                "",
                Optional.empty(),
                true,
                Optional.of("test:old-name"),
                OptionalDouble.of(LANE_MERCURY_VENUS_KM),
                0L));
        Stations s = stations(store, null);

        assertThat(refused(s.make(ana, "s", LANE_MERCURY_VENUS))).isEqualTo("Station.LaneTaken");
        assertThat(s.make(ana, "s", LANE_VENUS_EARTH).isSuccess()).isTrue();
    }

    @Test
    void theSavedDistanceSurvivesEveryOtherChange() {
        Station micro = station().withLane("lane", OptionalDouble.of(5));
        for (Station changed : List.of(
                micro.following("", Optional.empty()),
                micro.withMicroPlanet(true),
                micro.named("x"),
                micro.withState(Station.State.CLOSED),
                micro.claimed("c"),
                micro.with(bo),
                micro.without(bo),
                micro.handedTo(bo))) {
            assertThat(changed.laneKm()).hasValue(5);
        }
    }

    private Station other() {
        return new Station(
                "o",
                1,
                "Other",
                bo,
                Set.of(),
                Station.State.OPEN,
                "claim",
                "",
                Optional.empty(),
                false,
                Optional.empty());
    }

    @Test
    void anOldStationFileLoadsWithoutALane() throws IOException {
        String owner = ana.value().toString();
        Files.writeString(file, """
                { "version": 1, "nextSpot": 1, "names": {}, "hits": {},
                  "stations": [ { "id": "s", "spot": 0, "name": "Home", "owner": "%s", "members": [],
                    "state": "OPEN", "claim": "claim", "link": "" } ] }
                """.formatted(owner));
        JsonStationStore store = new JsonStationStore(folder, log);
        assertThat(store.readable()).isTrue();
        assertThat(store.all()).extracting(Station::microPlanet).containsExactly(false);
        assertThat(store.all()).extracting(Station::lane).containsExactly(Optional.empty());
    }

    @Test
    void aStepTwoMicroPlanetFileLoadsWithNoLane() throws IOException {
        String owner = ana.value().toString();
        Files.writeString(file, """
                { "version": 1, "nextSpot": 1, "names": {}, "hits": {},
                  "stations": [ { "id": "s", "spot": 0, "name": "Home", "owner": "%s", "members": [],
                    "state": "OPEN", "claim": "claim", "link": "", "microPlanet": true } ] }
                """.formatted(owner));
        JsonStationStore store = new JsonStationStore(folder, log);
        assertThat(store.readable()).isTrue();
        assertThat(store.all()).extracting(Station::microPlanet).containsExactly(true);
        assertThat(store.all()).extracting(Station::lane).containsExactly(Optional.empty());
    }

    @Test
    void undoReturnsToNoneAtThePositionAtThatTimeAndThenStaysStill() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        double now = SkyModel.days(START);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();

        OpenSpace space = areas.space().orElseThrow();
        Vec expected = space.lanePosition(LANE_MERCURY_VENUS_KM, now).orElseThrow();

        assertThat(s.undo(ana, "s").isSuccess()).isTrue();
        Station back = store.all().getFirst();
        assertThat(back.microPlanet()).isFalse();
        assertThat(back.link()).isEmpty();
        assertThat(back.lane()).isEmpty();
        assertThat(back.still()).hasValue(expected);
    }

    private StationLinks links(Stations s, SpaceAreas areas) {
        StationHits hits = new StationHits(s, null, places, clocks, null, null, (player, key) -> key, log);
        hits.use(() -> true);
        return new StationLinks(s, areas, hits, places, clocks);
    }

    private Station plain(String id, int spot, PlayerId owner) {
        return new Station(
                id,
                spot,
                "Name " + id,
                owner,
                Set.of(),
                Station.State.OPEN,
                "claim",
                "",
                Optional.of(STILL),
                false,
                Optional.empty());
    }

    /** "s" in the Mercury-Venus lane, "o" of bo still by itself. */
    private JsonStationStore planetAndOther(SpaceAreas areas) {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        store.save(plain("o", 1, bo));
        assertThat(stations(store, null, areas)
                        .make(ana, "s", LANE_MERCURY_VENUS)
                        .isSuccess())
                .isTrue();
        return store;
    }

    private static Station saved(JsonStationStore store, String id) {
        return store.all().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
    }

    private static Vec beside(OpenSpace space, double day) {
        return space.lanePosition(LANE_MERCURY_VENUS_KM, day).orElseThrow().plus(new Vec(112, 0, 0));
    }

    private static List<String> offered(StationLinks links, PlayerId actor, String id) {
        return links.choices(actor, id).value().stream().map(LinkChoice::body).toList();
    }

    @Test
    void anotherStationFollowsAMicroPlanetAndMovesInItsLane() {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        StationLinks links = links(stations(store, null, areas), areas);

        assertThat(offered(links, bo, "o")).contains("s").doesNotContain("o");
        assertThat(links.follow(bo, "o", "s").isSuccess()).isTrue();
        assertThat(saved(store, "o").link()).isEqualTo("s");
        assertThat(saved(store, "o").microPlanet()).isFalse();
        assertThat(saved(new JsonStationStore(folder, log), "o")).isEqualTo(saved(store, "o"));

        clocks.main = START.plusDays(40);
        assertThat(links.follow(bo, "o", "").isSuccess()).isTrue();
        assertThat(saved(store, "o").still()).hasValue(beside(areas.space().orElseThrow(), now()));
        assertThat(saved(store, "o").lane()).isEmpty();
    }

    @Test
    void followingAPlanetAfterwardsLeavesTheLane() {
        SpaceAreas areas = roomyAreas();
        JsonStationStore store = planetAndOther(areas);
        StationLinks links = links(stations(store, null, areas), areas);
        assertThat(links.follow(bo, "o", "s").isSuccess()).isTrue();
        String planet = offered(links, bo, "o").stream()
                .filter(id -> id.contains(":"))
                .findFirst()
                .orElseThrow();

        assertThat(links.follow(bo, "o", planet).isSuccess()).isTrue();
        assertThat(saved(store, "o").lane()).isEmpty();
        assertThat(saved(store, "o").laneKm()).isEmpty();
    }

    @Test
    void aMicroPlanetIsNotOfferedToItselfAndAnOrdinaryStationToNobody() {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        StationLinks links = links(stations(store, null, areas), areas);

        assertThat(offered(links, ana, "s")).doesNotContain("s", "o");
        assertThat(links.follow(ana, "s", "s").error().code()).isEqualTo("Station.MicroPlanet");
    }

    @Test
    void aFollowerIsNotItselfOfferedToFollow() {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        store.save(plain("u", 2, bo));
        StationLinks links = links(stations(store, null, areas), areas);
        assertThat(links.follow(bo, "o", "s").isSuccess()).isTrue();

        assertThat(offered(links, bo, "u")).contains("s").doesNotContain("o");
    }

    @Test
    void aMicroPlanetCannotFollowAnother() {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        Stations s = stations(store, null, areas);
        knownAirAt(new Spot(OPEN, StationGrid.x(1), 120, StationGrid.z(1)));
        assertThat(s.make(bo, "o", LANE_EARTH_MARS).isSuccess()).isTrue();
        Station before = saved(store, "s");

        assertThat(links(s, areas).follow(ana, "s", "o").error().code()).isEqualTo("Station.MicroPlanet");
        assertThat(saved(store, "s")).isEqualTo(before);
    }

    @Test
    void aStationWithAHitWithinADayCannotStartFollowing() {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        double soon = now() + 3_600 / clocks.mainDaySeconds();
        store.note("o", new HitNotes(STILL, List.of(new Hits.Hit("multiversaltale:earth", soon, soon + 1)), ""));
        Stations s = stations(store, null, areas);

        assertThat(links(s, areas).follow(bo, "o", "s").error().code()).isEqualTo("Station.Locked");
        assertThat(saved(store, "o")).isEqualTo(plain("o", 1, bo));
    }

    @Test
    void aFollowerHasNoHitAndAnOlderFarOneDoesNotMoveWithIt() {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        double later = now() + 10;
        store.note("o", new HitNotes(STILL, List.of(new Hits.Hit("multiversaltale:earth", later, later + 1)), ""));
        Stations s = stations(store, null, areas);
        StationHits hits = new StationHits(s, null, places, clocks, null, null, (player, key) -> key, log);
        hits.use(() -> true);
        assertThat(new StationLinks(s, areas, hits, places, clocks)
                        .follow(bo, "o", "s")
                        .isSuccess())
                .isTrue();

        clocks.main = START.plusDays(10).plusHours(1);
        assertThat(hits.held(saved(store, "o"))).isFalse();
        assertThat(s.undo(ana, "s").isSuccess()).isTrue();
        // Where it is left is another spot, so what was announced for the old one is not its hit.
        assertThat(hits.held(saved(store, "o"))).isFalse();
    }

    @Test
    void aMicroPlanetUndoneWhileSomebodyFollowsItLeavesNoHalfFollower() {
        SpaceAreas areas = areas();
        planetAndOther(areas);
        // The undo lands before the n-th look the follow takes at the stations, for every n.
        for (int n = 1; n <= 12; n++) {
            JsonStationStore store = new JsonStationStore(folder, log);
            store.save(plain("o", 1, bo));
            store.save(station()
                    .following("", Optional.empty())
                    .withLane(LANE_MERCURY_VENUS, OptionalDouble.of(LANE_MERCURY_VENUS_KM))
                    .withMicroPlanet(true));
            int[] left = {n};
            Runnable[] undo = {() -> {}};
            StationStore racing = racing(store, () -> {
                if (--left[0] == 0) {
                    undo[0].run();
                }
            });
            Stations s = stations(racing, null, areas);
            undo[0] = () -> assertThat(s.undo(ana, "s").isSuccess()).isTrue();

            links(s, areas).follow(bo, "o", "s");

            Station follower = saved(store, "o");
            if (saved(store, "s").microPlanet()) {
                assertThat(follower.lane()).as("look %s", n).hasValue(LANE_MERCURY_VENUS);
            } else {
                assertThat(follower.link()).as("look %s", n).isEmpty();
                assertThat(follower.lane()).as("look %s", n).isEmpty();
            }
        }
    }

    private static StationStore racing(StationStore store, Runnable beforeLook) {
        return new StationStore() {
            @Override
            public boolean readable() {
                return store.readable();
            }

            @Override
            public List<Station> all() {
                beforeLook.run();
                return List.copyOf(store.all());
            }

            @Override
            public OptionalInt takeSpot(IntPredicate fits) {
                return store.takeSpot(fits);
            }

            @Override
            public int skipSpot(IntPredicate fits) {
                return store.skipSpot(fits);
            }

            @Override
            public boolean save(Station station) {
                return store.save(station);
            }

            @Override
            public boolean saveAll(List<Station> changed) {
                return store.saveAll(changed);
            }

            @Override
            public boolean remove(String id) {
                return store.remove(id);
            }

            @Override
            public Optional<HitNotes> hitNotes(String station) {
                return store.hitNotes(station);
            }
        };
    }

    @Test
    void microPlanetsCountAmongTheFiveListed() {
        SpaceAreas areas = roomyAreas();
        JsonStationStore store = planetAndOther(areas);
        store.save(plain("t", 2, ana)
                .following("", Optional.empty())
                .withLane(LANE_EARTH_MARS, OptionalDouble.of(LANE_EARTH_MARS_KM))
                .withMicroPlanet(true));
        StationLinks links = links(stations(store, null, areas), areas);

        // Four planets and two micro-planets to pick from.
        assertThat(links.choices(bo, "o").value()).hasSize(5);
    }

    @Test
    void aMicroPlanetUndoneBeforeTheFollowIsNotOffered() {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        Stations s = stations(store, null, areas);
        StationLinks links = links(s, areas);
        assertThat(s.undo(ana, "s").isSuccess()).isTrue();

        assertThat(links.follow(bo, "o", "s").error().code()).isEqualTo("Station.NotOffered");
    }

    @Test
    void undoAndCloseLeaveEveryFollowerStillWhereItIs() {
        for (boolean close : new boolean[] {false, true}) {
            SpaceAreas areas = areas();
            clocks.main = START;
            JsonStationStore store = planetAndOther(areas);
            store.save(plain("p", 2, bo));
            store.save(plain("u", 3, bo));
            Stations s = stations(store, null, areas);
            StationLinks links = links(s, areas);
            assertThat(links.follow(bo, "o", "s").isSuccess()).isTrue();
            assertThat(links.follow(bo, "p", "s").isSuccess()).isTrue();

            clocks.main = START.plusDays(12);
            assertThat((close ? s.close(ana, "s") : s.undo(ana, "s")).isSuccess())
                    .isTrue();

            JsonStationStore reloaded = new JsonStationStore(folder, log);
            for (String id : List.of("o", "p")) {
                assertThat(saved(reloaded, id).link()).isEmpty();
                assertThat(saved(reloaded, id).lane()).isEmpty();
                assertThat(saved(reloaded, id).still())
                        .hasValue(beside(areas.space().orElseThrow(), now()));
            }
            assertThat(saved(reloaded, "u")).isEqualTo(plain("u", 3, bo));
        }
    }

    @Test
    void anUndoThatCannotBeSavedMovesNoFollower() throws IOException {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        Stations s = stations(store, null, areas);
        assertThat(links(s, areas).follow(bo, "o", "s").isSuccess()).isTrue();
        List<Station> before = store.all().stream().toList();
        Files.createDirectory(file.resolveSibling("stations.json.tmp"));

        assertThat(refused(s.undo(ana, "s"))).isEqualTo("Station.NotSaved");
        assertThat(store.all().stream().toList()).isEqualTo(before);
    }

    @Test
    void aFollowerThatBecomesAMicroPlanetStopsFollowing() {
        SpaceAreas areas = areas();
        JsonStationStore store = planetAndOther(areas);
        Stations s = stations(store, null, areas);
        assertThat(links(s, areas).follow(bo, "o", "s").isSuccess()).isTrue();
        knownAirAt(new Spot(OPEN, StationGrid.x(1), 120, StationGrid.z(1)));

        assertThat(s.make(bo, "o", LANE_EARTH_MARS).isSuccess()).isTrue();
        assertThat(saved(store, "o").link()).isEmpty();
        assertThat(saved(store, "o").lane()).hasValue(LANE_EARTH_MARS);

        Station made = saved(store, "o");
        assertThat(s.undo(ana, "s").isSuccess()).isTrue();
        assertThat(saved(store, "o")).isEqualTo(made);
    }

    @Test
    void aStationMadeOnAMicroPlanetDeckLinksToNearestBody() throws Exception {
        newStationOnDeck("", true);
    }

    @Test
    void aStationMadeOnAFollowersDeckLinksToNearestBody() throws Exception {
        newStationOnDeck("m", false);
    }

    /** The deck stood on is in the Mercury-Venus lane: a micro-planet, or a station following one. */
    private void newStationOnDeck(String link, boolean microPlanet) throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(new Station(
                "s",
                0,
                "Home",
                ana,
                Set.of(),
                Station.State.OPEN,
                "claim",
                link,
                Optional.empty(),
                microPlanet,
                Optional.of(LANE_MERCURY_VENUS)));
        Movers movers = new Movers() {
            @Override
            public Optional<Spot> feet(PlayerId player) {
                return Optional.of(new Spot(OPEN, StationGrid.x(0), 120, StationGrid.z(0)));
            }

            @Override
            public CompletableFuture<Optional<Spot>> near(Spot spot) {
                return CompletableFuture.completedFuture(Optional.empty());
            }

            @Override
            public CompletableFuture<Optional<Spot>> entrance(String world, boolean ground) {
                return CompletableFuture.completedFuture(Optional.empty());
            }

            @Override
            public CompletableFuture<Optional<Spot>> mainEntrance() {
                return CompletableFuture.completedFuture(Optional.empty());
            }

            @Override
            public void whenPlaced(Rule rule) {}

            @Override
            public CompletableFuture<Void> move(PlayerId player, Spot to) {
                return CompletableFuture.completedFuture(null);
            }
        };
        Purse purse = new Purse() {
            @Override
            public CompletableFuture<Boolean> has(PlayerId player, int ironBars, int copperBars) {
                return CompletableFuture.completedFuture(true);
            }

            @Override
            public CompletableFuture<Boolean> take(PlayerId player, int ironBars, int copperBars) {
                return CompletableFuture.completedFuture(true);
            }
        };
        PlaceWorlds worlds =
                new PlaceWorlds(places, sheet -> CompletableFuture.completedFuture(null), log, new FakeClock());
        StationDeck deck = new StationDeck() {
            @Override
            public CompletableFuture<Outcome> place(Spot middle) {
                return CompletableFuture.completedFuture(Outcome.PLACED);
            }

            @Override
            public CompletableFuture<Void> remove(Spot middle) {
                return CompletableFuture.completedFuture(null);
            }
        };
        SpaceAreas areas = new SpaceAreas(places, movers, layouts(1e9), clocks, log);
        areas.build(Optional.of(new SkyRules(Month.REAL, true, OptionalInt.empty(), EclipseRate.REAL)));
        Permissions permissions = (player, node) -> node.equals(ADMIN) ? player.equals(admin) : allowed;
        Combat combat = player -> false;
        Stations s = new Stations(store, deck, purse, places, worlds, permissions, log, events, areas, rooms);
        s.use(combat, settings, claims, null);

        PlayerId visitor = PlayerId.of(UUID.randomUUID());
        // A day on which a planet, not the Sun, is nearest to the lane.
        OpenSpace space = areas.space().orElseThrow();
        String nearest = Positions.SUN;
        for (int day = 0; day < 2000 && nearest.equals(Positions.SUN); day++) {
            clocks.main = START.plusDays(day);
            nearest = space.nearest(
                            space.lanePosition(LANE_MERCURY_VENUS_KM, now()).orElseThrow(), now())
                    .orElseThrow();
        }
        assertThat(nearest).isNotIn(Positions.SUN, OpenSpace.HOME);
        Result<Station> created = s.create(visitor, "New").join();
        assertThat(created.isSuccess()).isTrue();
        // The new station goes with the body nearest the micro-planet's lane, not with the Moon.
        assertThat(created.value().link()).isEqualTo(nearest);
    }

    private double now() {
        return SkyModel.days(clocks.main);
    }

    /** Wires the station with hits whose announced hit runs from fromDays to toDays. */
    private Stations stationsWithHits(JsonStationStore store, double fromDays, double toDays) {
        Stations s = stations(store, null);
        StationHits hits = new StationHits(s, null, places, clocks, null, null, (player, key) -> key, log);
        hits.use(() -> true);
        store.note("s", new HitNotes(STILL, List.of(new Hits.Hit("multiversaltale:earth", fromDays, toDays)), ""));
        s.use(player -> false, settings, claims, hits);
        return s;
    }

    /* ---------- MT-520 step 3: shrink rule ---------- */

    /** A micro-planet "s" whose air is known (27 blocks, under half of the default 30,000 threshold). */
    private Stations microPlanet() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        return s;
    }

    private static Station micro(Stations s) {
        return s.all().stream()
                .filter(station -> station.id().equals("s"))
                .findFirst()
                .orElseThrow();
    }

    private StationShrink shrink(Stations s) {
        FakePlayers players = new FakePlayers();
        players.join(new PlayerInfo(ana, "Ana"));
        FakeMessenger messenger = new FakeMessenger();
        return new StationShrink(s, rooms, places, settings, clock, players, messenger, (player, key) -> key, log);
    }

    private void tickTenMinutes(StationShrink shrink) {
        clock.now = clock.now.plusSeconds(600);
        shrink.tick(OPEN);
    }

    @Test
    void underHalfAirCountsExactlyHalfDoesNotOddThresholdToo() throws Exception {
        Stations s = microPlanet();
        StationShrink shrink = shrink(s);
        shrink.tick(OPEN); // baseline: no time is fabricated before the first check
        settings.microPlanetAir = 55; // half is 27.5, air 27 is under half
        tickTenMinutes(shrink);
        assertThat(micro(s).shrinkSeconds()).isEqualTo(600);
        assertThat(micro(s).microPlanet()).isTrue();

        // exactly half (54 / 2 == 27) does not count: the clock resets
        settings.microPlanetAir = 54;
        tickTenMinutes(shrink);
        assertThat(micro(s).shrinkSeconds()).isZero();
        assertThat(micro(s).microPlanet()).isTrue();

        // above half resets too
        settings.microPlanetAir = 53;
        tickTenMinutes(shrink);
        assertThat(micro(s).shrinkSeconds()).isZero();
    }

    @Test
    void unknownAirNeitherAddsNorResets() throws Exception {
        Stations s = microPlanet();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        StationShrink shrink = shrink(s);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // air known and under half: 600 s
        assertThat(micro(s).shrinkSeconds()).isEqualTo(600);

        // unload the machine: the air count becomes unknown, so nothing changes
        rooms.unload(OPEN, MACHINE);
        assertThat(rooms.stationAir(MIDDLE)).isEmpty();
        tickTenMinutes(shrink);
        assertThat(micro(s).shrinkSeconds()).isEqualTo(600);
        assertThat(micro(s).microPlanet()).isTrue();
    }

    @Test
    void knownAtOrAboveHalfResetsTheClock() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station().withShrinkSeconds(600));
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        settings.microPlanetAir = 54; // half is 27, air 27 is exactly half
        StationShrink shrink = shrink(s);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // known at half: resets to zero
        assertThat(micro(s).shrinkSeconds()).isZero();
        assertThat(micro(s).microPlanet()).isTrue();
    }

    @Test
    void serverOffTimeIsCappedToOneCheckInterval() throws Exception {
        Stations s = microPlanet();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        StationShrink shrink = shrink(s);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // 600 s
        clock.now = clock.now.plus(Duration.ofDays(1)); // server was off for a day
        shrink.tick(OPEN); // one check adds at most one interval: 600 s, not 86,400 s
        assertThat(micro(s).shrinkSeconds()).isEqualTo(1200);
    }

    @Test
    void shrinkTimeIsSavedAndReloaded() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        Station micro = micro(s).withShrinkSeconds(1234);
        assertThat(store.save(micro)).isTrue();

        JsonStationStore reloaded = new JsonStationStore(folder, log);
        assertThat(reloaded.all().stream()
                        .filter(st -> st.id().equals("s"))
                        .findFirst()
                        .get()
                        .shrinkSeconds())
                .isEqualTo(1234L);

        // an old file without the field loads as zero
        String owner = ana.value().toString();
        Files.writeString(file, """
                { "version": 1, "nextSpot": 1, "names": {}, "hits": {},
                  "stations": [ { "id": "s", "spot": 0, "name": "Home", "owner": "%s", "members": [],
                    "state": "OPEN", "claim": "claim", "link": "", "microPlanet": true } ] }
                """.formatted(owner));
        assertThat(new JsonStationStore(folder, log)
                        .all().stream()
                                .filter(st -> st.id().equals("s"))
                                .findFirst()
                                .get()
                                .shrinkSeconds())
                .isZero();
    }

    @Test
    void refusedUndoLeavesEverythingAndRetries() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        Station micro = micro(s).withShrinkSeconds(StationShrink.LIMIT_SECONDS - 1);
        assertThat(store.save(micro)).isTrue();

        // No open space: nobody knows where the lane is, so the shrink undo is refused and nothing changes.
        Stations noSpace = stations(store, null, null);
        StationShrink shrink = shrink(noSpace);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // shrink attempted, refused (sky/day unknown), everything left as it was
        assertThat(micro(s).shrinkSeconds()).isEqualTo(StationShrink.LIMIT_SECONDS - 1);
        assertThat(micro(s).microPlanet()).isTrue();
        assertThat(micro(s).lane()).hasValue(LANE_MERCURY_VENUS);
    }

    @Test
    void thresholdIsReadAtEachCheck() throws Exception {
        Stations s = microPlanet();
        StationShrink shrink = shrink(s);
        shrink.tick(OPEN); // baseline
        settings.microPlanetAir = 55; // air 27 is under half of 55
        tickTenMinutes(shrink);
        assertThat(micro(s).shrinkSeconds()).isEqualTo(600);
        settings.microPlanetAir = 54; // air 27 is exactly half of 54: resets
        tickTenMinutes(shrink);
        assertThat(micro(s).shrinkSeconds()).isZero();
    }

    @Test
    void manualUndoClearsTheShrinkTime() throws Exception {
        Stations s = microPlanet();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        StationShrink shrink = shrink(s);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // 600 s
        assertThat(micro(s).shrinkSeconds()).isEqualTo(600);

        assertThat(s.undo(ana, "s").isSuccess()).isTrue();
        assertThat(micro(s).microPlanet()).isFalse();
        assertThat(micro(s).shrinkSeconds()).isZero();
    }

    @Test
    void closedStationIsNotChecked() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        StationShrink shrink = shrink(s);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // 600 s
        assertThat(micro(s).shrinkSeconds()).isEqualTo(600);
        assertThat(s.close(ana, "s").isSuccess()).isTrue();
        tickTenMinutes(shrink); // skipped: the station is closed
        JsonStationStore reloaded = new JsonStationStore(folder, log);
        Station closed = reloaded.all().stream()
                .filter(st -> st.id().equals("s"))
                .findFirst()
                .get();
        assertThat(closed.state()).isEqualTo(Station.State.CLOSED);
        assertThat(closed.shrinkSeconds()).isEqualTo(600);
        assertThat(closed.microPlanet()).isTrue();
    }

    @Test
    void warnedOnceWhenTimeStartsNotEveryCheckAndAgainAfterReset() throws Exception {
        Stations s = microPlanet();
        settings.microPlanetAir = 30_000;
        FakePlayers players = new FakePlayers();
        players.join(new PlayerInfo(ana, "Ana"));
        FakeMessenger messenger = new FakeMessenger();
        StationShrink shrink = new StationShrink(
                s,
                rooms,
                places,
                settings,
                clock,
                players,
                messenger,
                (player, key) -> Lang.read("en-US").get(key),
                log);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // time starts: warns once
        assertThat(messenger.textsTo(ana)).hasSize(1);
        assertThat(messenger.textsTo(ana).get(0)).contains("Home").contains("30000");
        tickTenMinutes(shrink); // running: no repeat every check
        assertThat(messenger.textsTo(ana)).hasSize(1);

        // reset, then a new start warns again
        settings.microPlanetAir = 54;
        tickTenMinutes(shrink); // resets
        assertThat(micro(s).shrinkSeconds()).isZero();
        settings.microPlanetAir = 30_000;
        tickTenMinutes(shrink); // starts again: warns again
        assertThat(messenger.textsTo(ana)).hasSize(2);
    }

    @Test
    void joinWarnsWhileRunning() throws Exception {
        Stations s = microPlanet();
        settings.microPlanetAir = 30_000;
        FakePlayers players = new FakePlayers();
        players.join(new PlayerInfo(ana, "Ana"));
        FakeMessenger messenger = new FakeMessenger();
        StationShrink shrink = new StationShrink(
                s,
                rooms,
                places,
                settings,
                clock,
                players,
                messenger,
                (player, key) -> Lang.read("en-US").get(key),
                log);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // time starts, shrinkSeconds = 600 (one start warning)
        assertThat(messenger.textsTo(ana)).hasSize(1);
        shrink.warnJoin(ana); // next join while running: warned again
        assertThat(messenger.textsTo(ana)).hasSize(2);
        assertThat(messenger.textsTo(ana).get(1)).contains("Home").contains("30000");
    }

    @Test
    void shrinkingSendsDoneMessageAndBecomesOrdinary() throws Exception {
        Stations s = microPlanet();
        settings.microPlanetAir = 30_000;
        FakePlayers players = new FakePlayers();
        players.join(new PlayerInfo(ana, "Ana"));
        FakeMessenger messenger = new FakeMessenger();
        StationShrink shrink = new StationShrink(
                s,
                rooms,
                places,
                settings,
                clock,
                players,
                messenger,
                (player, key) -> Lang.read("en-US").get(key),
                log);
        Station micro = micro(s).withShrinkSeconds(StationShrink.LIMIT_SECONDS - 1);
        s.saveStation(micro);
        shrink.tick(OPEN); // baseline
        tickTenMinutes(shrink); // reaches the limit: shrinks
        assertThat(micro(s).microPlanet()).isFalse();
        assertThat(micro(s).shrinkSeconds()).isZero();
        assertThat(messenger.textsTo(ana)).anyMatch(text -> text.contains("is now an ordinary station"));
    }

    @Test
    void tenMinuteGateCountsOncePerInterval() throws Exception {
        settings.microPlanetAir = 27; // air 27 meets the threshold, so make succeeds
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        FakePlayers players = new FakePlayers();
        players.join(new PlayerInfo(ana, "Ana"));
        FakeMessenger messenger = new FakeMessenger();
        StationShrink shrink =
                new StationShrink(s, rooms, places, settings, clock, players, messenger, (player, key) -> key, log);
        shrink.tick(OPEN); // baseline: lastCheck = now, nothing counted
        // Drive tick() in 50 ms steps across 10 minutes: only one check may fire, adding one interval (600 s).
        for (int i = 0; i < 12000; i++) {
            clock.now = clock.now.plusMillis(50);
            shrink.tick(OPEN);
        }
        assertThat(micro(s).shrinkSeconds()).isEqualTo(600);
        assertThat(micro(s).microPlanet()).isTrue();
        // Across another 10 minutes: exactly one more interval, never the skipped server-off time.
        for (int i = 0; i < 12000; i++) {
            clock.now = clock.now.plusMillis(50);
            shrink.tick(OPEN);
        }
        assertThat(micro(s).shrinkSeconds()).isEqualTo(1200);
    }

    @Test
    void oneCheckBeforeLimitDoesNotShrinkAtLimitShrinks() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        StationShrink shrink = shrink(s);
        shrink.tick(OPEN); // baseline
        // One interval before the limit lands at LIMIT - 1: no shrink.
        Station justBefore =
                micro(s).withShrinkSeconds(StationShrink.LIMIT_SECONDS - StationShrink.INTERVAL_SECONDS - 1);
        s.saveStation(justBefore);
        clock.now = clock.now.plusSeconds(600);
        shrink.tick(OPEN);
        assertThat(micro(s).microPlanet()).isTrue();
        assertThat(micro(s).shrinkSeconds()).isEqualTo(StationShrink.LIMIT_SECONDS - 1);
        // At the limit: shrinks.
        Station atLimit = micro(s).withShrinkSeconds(StationShrink.LIMIT_SECONDS - StationShrink.INTERVAL_SECONDS);
        s.saveStation(atLimit);
        clock.now = clock.now.plusSeconds(600);
        shrink.tick(OPEN);
        assertThat(micro(s).microPlanet()).isFalse();
        assertThat(micro(s).shrinkSeconds()).isZero();
    }

    @Test
    void restartContinuesFromSavedCountAndShrinksAtRightCheck() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations first = stations(store, null, areas);
        assertThat(first.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        StationShrink shrink = shrink(first);
        shrink.tick(OPEN); // baseline
        clock.now = clock.now.plusSeconds(600);
        shrink.tick(OPEN); // count = 600
        assertThat(micro(first).shrinkSeconds()).isEqualTo(600);

        // Restart: a new store AND a new StationShrink continue from the saved count.
        JsonStationStore again = new JsonStationStore(folder, log);
        Stations second = stations(again, null, areas);
        assertThat(micro(second).shrinkSeconds()).isEqualTo(600);
        StationShrink shrink2 = shrink(second);
        shrink2.tick(OPEN); // baseline
        clock.now = clock.now.plusSeconds(600);
        shrink2.tick(OPEN); // 600 + 600 = 1200
        assertThat(micro(second).shrinkSeconds()).isEqualTo(1200);

        // One interval from the limit: lands exactly on LIMIT and shrinks.
        Station nearLimit =
                micro(second).withShrinkSeconds(StationShrink.LIMIT_SECONDS - StationShrink.INTERVAL_SECONDS);
        second.saveStation(nearLimit);
        shrink2.tick(OPEN); // baseline
        clock.now = clock.now.plusSeconds(600);
        shrink2.tick(OPEN); // LIMIT -> shrinks
        assertThat(micro(second).microPlanet()).isFalse();
    }

    @Test
    void hoursLeftRoundsUp() throws Exception {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        SpaceAreas areas = areas();
        Stations s = stations(store, null, areas);
        assertThat(s.make(ana, "s", LANE_MERCURY_VENUS).isSuccess()).isTrue();
        settings.microPlanetAir = 30_000; // air 27 is under half of 30,000
        FakePlayers players = new FakePlayers();
        players.join(new PlayerInfo(ana, "Ana"));
        FakeMessenger messenger = new FakeMessenger();
        StationShrink shrink = new StationShrink(
                s,
                rooms,
                places,
                settings,
                clock,
                players,
                messenger,
                (player, key) -> Lang.read("en-US").get(key),
                log);
        // 20 minutes left: rounds up to "1 h", never "0 h".
        Station twentyMinutesLeft = micro(s).withShrinkSeconds(StationShrink.LIMIT_SECONDS - 1200);
        s.saveStation(twentyMinutesLeft);
        shrink.warnJoin(ana);
        assertThat(messenger.textsTo(ana)).hasSize(1);
        assertThat(messenger.textsTo(ana).get(0)).contains("1 h").contains("checked time");
    }
}
