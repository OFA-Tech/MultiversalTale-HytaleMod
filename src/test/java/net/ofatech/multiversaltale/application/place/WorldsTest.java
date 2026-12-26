package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.DayStarted;
import net.ofatech.multiversaltale.domain.event.NightStarted;
import net.ofatech.multiversaltale.domain.event.PlaceChanged;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.WorldDetails;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class WorldsTest {

    private static final String MOON = "test_moon";
    private static final LocalDateTime NOON = LocalDateTime.of(1, 1, 2, 12, 0);

    private final AtomicReference<PlaceCatalog> catalog = new AtomicReference<>(catalog(1.62));
    private final Places places = Places.withoutOwners(catalog::get);
    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakeSkyWorlds worlds = new FakeSkyWorlds("default");
    private final List<String> said = new ArrayList<>();
    private boolean ours = true;
    private final WorldsService service =
            new WorldsService(places, world -> ours, clocks, worlds, null, new RecordingLog());

    @Test
    void anOpenPlaceTellsItsSheetItsTimeAndWhereItStands() {
        clocks.times.put(MOON, NOON);

        WorldDetails moon = service.at(MOON);

        assertThat(moon.place()).contains("test:moon");
        assertThat(moon.time()).contains(NOON);
        assertThat(moon.daytime()).contains(true);
        assertThat(moon.toSun().orElseThrow().y()).isCloseTo(0.894, org.assertj.core.api.Assertions.within(0.001));
        assertThat(moon.circles()).contains("multiversaltale:earth");
        assertThat(moon.moons()).isEmpty();
        assertThat(moon.gravity()).isEqualTo(known(1.62));
        assertThat(moon.airDensity()).isInstanceOf(Fact.Unknown.class);
    }

    @Test
    void everyValueOfASheetIsToldFromItsOwnField() {
        catalog.set(new PlaceCatalog(
                List.of(new PlaceSheet(
                        "test:moon",
                        "name",
                        "terrain",
                        "weather",
                        known(1.0),
                        known(2.0),
                        known(Map.of("oxygen", 0.5)),
                        known(4.0),
                        known(5.0),
                        known(6.0),
                        known(7.0),
                        known(8.0),
                        false,
                        List.of(),
                        Map.of(),
                        known(3.0),
                        List.of())),
                List.of(),
                List.of()));
        places.reload();

        WorldDetails moon = service.at(MOON);

        assertThat(moon.gravity()).isEqualTo(known(1.0));
        assertThat(moon.pressure()).isEqualTo(known(2.0));
        assertThat(moon.airDensity()).isEqualTo(known(3.0));
        assertThat(moon.temperatureMin()).isEqualTo(known(4.0));
        assertThat(moon.temperatureMax()).isEqualTo(known(5.0));
        assertThat(moon.sunlight()).isEqualTo(known(6.0));
        assertThat(moon.dayLength()).isEqualTo(known(7.0));
        assertThat(moon.radiation()).isEqualTo(known(8.0));
        assertThat(moon.air()).isEqualTo(known(Map.of("oxygen", 0.5)));
    }

    @Test
    void aWorldWithNoSheetSaysWhyItKnowsNothing() {
        ours = false;

        WorldDetails lobby = service.at("lobby");

        assertThat(lobby.pressure()).isEqualTo(new Fact.Unknown<Double>("there is no place sheet for this world"));
        assertThat(lobby.radiation()).isEqualTo(new Fact.Unknown<Double>("there is no place sheet for this world"));
    }

    @Test
    void aClosedPlaceStillTellsItsSheetButNoTime() {
        WorldDetails moon = service.at(MOON);

        assertThat(moon.gravity()).isEqualTo(known(1.62));
        assertThat(moon.time()).isEmpty();
        assertThat(moon.daytime()).isEmpty();
        assertThat(moon.toSun()).isEmpty();
    }

    @Test
    void theMainWorldIsTheEarthWithItsMoonAndNoSheet() {
        clocks.times.put("default", NOON.withHour(3));

        WorldDetails main = service.at("default");

        assertThat(main.place()).contains("multiversaltale:earth");
        assertThat(main.daytime()).contains(false);
        assertThat(main.moons()).containsExactly("test:moon");
        assertThat(main.gravity()).isInstanceOf(Fact.Unknown.class);
    }

    @Test
    void theMainWorldTellsItsOwnValuesAndNoOtherWorldGetsThem() {
        catalog.set(withMain(9.81));
        places.reload();
        ours = false;

        assertThat(service.at("default").gravity()).isEqualTo(known(9.81));
        assertThat(service.at("default").airDensity()).isEqualTo(known(1.2));
        assertThat(service.at("default").dayLength()).isEqualTo(known(1.0));
        assertThat(service.at("lobby").gravity()).isInstanceOf(Fact.Unknown.class);
        assertThat(service.at(MOON).gravity()).isEqualTo(known(1.62));
    }

    @Test
    void aChangedValueOfTheMainWorldIsTold() {
        catalog.set(withMain(9.81));
        places.reload();
        DomainEventBus events = new DomainEventBus(new RecordingLog());
        events.subscribe(PlaceChanged.class, e -> said.add("changed " + e.place()));
        FakeScheduler scheduler = new FakeScheduler();
        new WorldsModule(places, world -> true, clocks, worlds, events)
                .start(new ModuleContext(null, null, events, scheduler, new RecordingLog()));
        events.publish(new ServerStarted());
        scheduler.runAll();

        catalog.set(withMain(5));
        places.reload();
        scheduler.runAll();

        assertThat(said).containsExactly("changed multiversaltale:earth");
    }

    private static PlaceCatalog withMain(double gravity) {
        PlaceCatalog usual = catalog(1.62);
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet main = new PlaceSheet(
                "multiversaltale:earth",
                "name",
                "",
                "",
                known(gravity),
                unknown,
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                known(1.0),
                unknown,
                false,
                List.of(),
                Map.of(),
                known(1.2),
                List.of());
        return new PlaceCatalog(usual.places(), usual.sky(), usual.problems(), Optional.of(main));
    }

    @Test
    void anotherWorldGivesItsTimeAndUnknownForTheRest() {
        clocks.times.put("lobby", NOON);
        clocks.times.put(MOON, NOON);
        ours = false;

        for (String world : List.of("lobby", MOON)) {
            WorldDetails other = service.at(world);
            assertThat(other.place()).isEmpty();
            assertThat(other.time()).contains(NOON);
            assertThat(other.moons()).isEmpty();
            assertThat(other.gravity()).isInstanceOf(Fact.Unknown.class);
        }
    }

    @Test
    void sunriseSunsetAndAChangedSheetAreToldOnce() {
        RecordingLog log = new RecordingLog();
        DomainEventBus events = new DomainEventBus(log);
        events.subscribe(DayStarted.class, e -> said.add("day " + e.world()));
        events.subscribe(NightStarted.class, e -> said.add("night " + e.world()));
        events.subscribe(PlaceChanged.class, e -> said.add("changed " + e.place()));
        FakeScheduler scheduler = new FakeScheduler();
        new WorldsModule(places, world -> !world.equals("default"), clocks, worlds, events)
                .start(new ModuleContext(null, null, events, scheduler, log));
        events.publish(new ServerStarted());
        clocks.times.put("default", NOON);
        clocks.times.put(MOON, NOON.withHour(0));
        scheduler.runAll();
        assertThat(said).isEmpty();
        assertThat(log.contains("could not be read")).isFalse();

        clocks.times.put("default", NOON.withHour(0));
        clocks.times.put(MOON, NOON);
        scheduler.runAll();
        scheduler.runAll();
        assertThat(said).containsExactly("night default", "day " + MOON);

        said.clear();
        catalog.set(catalog(1.7));
        places.reload();
        scheduler.runAll();
        scheduler.runAll();
        assertThat(said).containsExactly("changed test:moon");

        // A world that closed and opened again starts fresh.
        said.clear();
        clocks.times.remove(MOON);
        scheduler.runAll();
        clocks.times.put(MOON, NOON.withHour(0));
        scheduler.runAll();
        assertThat(said).isEmpty();
    }

    @Test
    void aPlaceAddedOrRemovedWhileTheServerRunsIsToldButNotTheFirstLook() {
        DomainEventBus events = new DomainEventBus(new RecordingLog());
        events.subscribe(PlaceChanged.class, e -> said.add("changed " + e.place()));
        FakeScheduler scheduler = new FakeScheduler();
        new WorldsModule(places, world -> true, clocks, worlds, events)
                .start(new ModuleContext(null, null, events, scheduler, new RecordingLog()));
        events.publish(new ServerStarted());
        scheduler.runAll();
        assertThat(said).isEmpty();

        PlaceCatalog full = catalog.get();
        catalog.set(new PlaceCatalog(List.of(), full.sky(), List.of()));
        places.reload();
        scheduler.runAll();
        scheduler.runAll();
        assertThat(said).containsExactly("changed test:moon");

        said.clear();
        catalog.set(full);
        places.reload();
        scheduler.runAll();
        scheduler.runAll();
        assertThat(said).containsExactly("changed test:moon");
    }

    @Test
    void theSunIsUpFromTwelveToFiveUntilTwelveMinutesPastSeven() {
        for (String time : List.of("04:47", "19:13", "00:00")) {
            clocks.times.put(MOON, NOON.with(java.time.LocalTime.parse(time)));
            assertThat(service.at(MOON).daytime()).as(time).contains(false);
        }
        for (String time : List.of("04:49", "19:11", "12:00")) {
            clocks.times.put(MOON, NOON.with(java.time.LocalTime.parse(time)));
            assertThat(service.at(MOON).daytime()).as(time).contains(true);
        }
    }

    private static <T> Fact<T> known(T value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    private static PlaceCatalog catalog(double gravity) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        PlaceSheet moon = new PlaceSheet(
                "test:moon",
                "name",
                "terrain",
                "weather",
                known(gravity),
                unknown,
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                false,
                List.of());
        SkyBody earth = body("multiversaltale:earth", "multiversaltale:sun");
        return new PlaceCatalog(List.of(moon), List.of(earth, body("test:moon", "multiversaltale:earth")), List.of());
    }

    private static SkyBody body(String id, String around) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new SkyBody(
                id,
                "name",
                unknown,
                unknown,
                Optional.of(new Orbit(around, unknown, unknown, unknown, false)),
                Optional.empty());
    }

    @Test
    void theSkyBodiesComeSortedById() {
        catalog.set(new PlaceCatalog(
                List.of(),
                List.of(body("test:z", "test:a"), body("test:a", "test:z"), body("test:m", "test:a")),
                List.of()));
        places.reload();

        assertThat(new WorldsService(places, world -> true, clocks, worlds, null, new RecordingLog()).bodies())
                .extracting(found -> found.id())
                .containsExactly("test:a", "test:m", "test:z");
    }

    @Test
    void placesOtherModsAddWhileTheServerStartsAreNotNews() {
        DomainEventBus events = new DomainEventBus(new RecordingLog());
        events.subscribe(PlaceChanged.class, e -> said.add("changed " + e.place()));
        FakeScheduler scheduler = new FakeScheduler();
        PlaceCatalog full = catalog.get();
        catalog.set(new PlaceCatalog(List.of(), full.sky(), List.of()));
        places.reload();
        new WorldsModule(places, world -> true, clocks, worlds, events)
                .start(new ModuleContext(null, null, events, scheduler, new RecordingLog()));
        scheduler.runAll();

        catalog.set(full);
        places.reload();
        events.publish(new ServerStarted());
        scheduler.runAll();

        assertThat(said).isEmpty();
    }

    @Test
    void aClockThatCannotBeReadGivesUnknownInsteadOfThrowing() {
        clocks.unreadable = MOON;
        RecordingLog log = new RecordingLog();
        WorldsService service = new WorldsService(places, world -> ours, clocks, worlds, null, log);

        service.at(MOON);
        WorldDetails moon = service.at(MOON);

        assertThat(log.lines).hasSize(1);

        assertThat(moon.time()).isEmpty();
        assertThat(moon.gravity()).isEqualTo(known(1.62));
    }

    @Test
    void anUnreadableSunIsLoggedOnceAMinuteEvenIfItWorkedInBetween() {
        RecordingLog log = new RecordingLog();
        FakeScheduler scheduler = new FakeScheduler();
        new WorldsModule(places, world -> true, clocks, worlds, new DomainEventBus(log))
                .start(new ModuleContext(null, null, new DomainEventBus(log), scheduler, log));
        clocks.unreadable = MOON;
        scheduler.runAll();
        scheduler.runAll();
        assertThat(log.lines).hasSize(1);

        clocks.unreadable = "";
        scheduler.runAll();
        clocks.unreadable = MOON;
        scheduler.runAll();
        assertThat(log.lines).hasSize(1);
    }

    @Test
    void aWorldThatCannotBeReadIsUnknownAndNoFault() {
        RecordingLog log = new RecordingLog();
        OwnWorlds broken = world -> {
            throw new IllegalStateException("closing");
        };

        clocks.times.put(MOON, java.time.LocalDateTime.of(2000, 1, 1, 12, 0));
        WorldDetails moon = new WorldsService(places, broken, clocks, worlds, null, log).at(MOON);
        assertThat(moon.world()).isEqualTo(MOON);
        assertThat(moon.place()).isEmpty();
        assertThat(moon.gravity()).isInstanceOf(Fact.Unknown.class);

        worlds.mainBroken = true;
        WorldsService service = new WorldsService(places, world -> true, clocks, worlds, null, log);
        assertThat(service.at(MOON).place()).isEmpty();
        assertThat(service.at(null).place()).isEmpty();
    }

    @Test
    void aPlaceAddedRightAfterTheServerStartedIsTold() {
        DomainEventBus events = new DomainEventBus(new RecordingLog());
        events.subscribe(PlaceChanged.class, e -> said.add("changed " + e.place()));
        FakeScheduler scheduler = new FakeScheduler();
        new WorldsModule(places, world -> true, clocks, worlds, events)
                .start(new ModuleContext(null, null, events, scheduler, new RecordingLog()));
        events.publish(new ServerStarted());

        catalog.set(withMain(9.81));
        places.reload();
        scheduler.runAll();

        assertThat(said).containsExactly("changed multiversaltale:earth");
    }

    @Test
    void atNoTimeOfDayIsItSaidToBeNightWhileTheSunStillBurns() {
        // About what Hytale lights: not evenly around noon.
        clocks.sunrise = 4.03;
        clocks.sunset = 17.57;
        DomainEventBus events = new DomainEventBus(new RecordingLog());
        events.subscribe(DayStarted.class, e -> said.add("day"));
        events.subscribe(NightStarted.class, e -> said.add("night"));
        FakeScheduler scheduler = new FakeScheduler();
        new WorldsModule(places, world -> true, clocks, worlds, events)
                .start(new ModuleContext(null, null, events, scheduler, new RecordingLog()));
        LocalDateTime midnight = NOON.withHour(0);
        clocks.times.put(MOON, midnight);
        scheduler.runAll();

        boolean day = false;
        for (int minute = 1; minute < 1440; minute++) {
            LocalDateTime now = midnight.plusMinutes(minute);
            clocks.times.put(MOON, now);
            scheduler.runAll();
            if (!said.isEmpty()) {
                day = said.removeFirst().equals("day");
            }
            assertThat(day).as("told at " + now).isEqualTo(clocks.sunUp(now));
            assertThat(service.at(MOON).daytime()).as("read at " + now).contains(clocks.sunUp(now));
        }
    }
}
