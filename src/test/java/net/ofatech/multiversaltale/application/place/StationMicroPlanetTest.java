package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.ofatech.multiversaltale.application.room.FakeBlocks;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.space.Hits;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.result.Result;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonStationStore;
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
    private boolean allowed = true;

    private Places places;
    private Rooms rooms;
    private FakeWorldClocks clocks;
    private Path file;

    @BeforeEach
    void start() {
        blocks.room(new Cell(1023, 99, -1), new Cell(1025, 101, 1));
        places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space()), List.of()));
        rooms = new Rooms(places, clock, Runnable::run);
        rooms.start(settings, log);
        clocks = new FakeWorldClocks();
        clocks.main = START;
        // One game day is one day of real time, so 23 h is 23/24 of a day and 25 h is 25/24.
        clocks.mainDaySeconds = 86_400;
        file = folder.resolve("stations.json");
    }

    private Station station() {
        return new Station("s", 0, "Home", ana, Set.of(), Station.State.OPEN, "claim", "", Optional.of(STILL), false);
    }

    private Stations stations(JsonStationStore store, StationHits hits) {
        Stations s = new Stations(
                store,
                null,
                null,
                places,
                null,
                (player, permission) -> permission.equals(ADMIN) ? player.equals(admin) : allowed,
                log,
                null,
                null,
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
        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.UnknownAir");
        assertThat(store.all().getFirst().microPlanet()).isFalse();
    }

    @Test
    void unknownAirRefusesMake() throws IOException {
        settings.microPlanetAir = 27;
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        String before = Files.readString(file);
        Stations s = stations(store, null);

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.UnknownAir");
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

        Result<Station> made = s.make(ana, "s");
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

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.NotEnoughAir");
        assertThat(store.all().getFirst().microPlanet()).isFalse();
    }

    @Test
    void makingItTwiceIsRefused() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);

        assertThat(s.make(ana, "s").isSuccess()).isTrue();
        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.Already");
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

        assertThat(refused(s.make(bo, "s"))).isEqualTo("Station.NotYours");
        assertThat(s.make(admin, "s").isSuccess()).isTrue();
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

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.Locked");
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

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.Locked");
    }

    @Test
    void anAnnouncedHitIn25HoursStillMakesIt() {
        settings.microPlanetAir = 27;
        knownAir();
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        double now = now();
        Stations s = stationsWithHits(store, now + 25.0 / 24, now + 2);

        assertThat(s.make(ana, "s").isSuccess()).isTrue();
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

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.NotSaved");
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
        assertThat(first.make(ana, "s").isSuccess()).isTrue();

        JsonStationStore again = new JsonStationStore(folder, log);
        assertThat(again.all()).extracting(Station::microPlanet).containsExactly(true);
        Stations second = stations(again, null);
        assertThat(refused(second.make(ana, "s"))).isEqualTo("Station.Already");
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
        assertThat(s.make(ana, "s").isSuccess()).isTrue();
        assertThat(store.remove("s")).isTrue();

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.Unknown");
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
                    results.add(s.make(ana, "s"));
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

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.Unreadable");
    }

    @Test
    void missingClaimsRefuseMake() {
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);
        s.use(player -> false, settings, null, null);

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.Claims");
    }

    @Test
    void notWorkingClaimsRefuseMake() {
        JsonStationStore store = new JsonStationStore(folder, log);
        store.save(station());
        Stations s = stations(store, null);
        claims.working = false;

        assertThat(refused(s.make(ana, "s"))).isEqualTo("Station.Claims");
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
}
