package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.ToDoubleFunction;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.SeasonChanged;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;
import net.ofatech.multiversaltale.domain.model.sky.Season;
import net.ofatech.multiversaltale.domain.model.sky.SeasonNow;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.SunOffers;
import net.ofatech.multiversaltale.domain.ports.game.WrittenCalendar;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeSkyFiles;
import net.ofatech.multiversaltale.fakes.FakeSkyTables;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SkySeasonTest {

    private static final String MAIN = "default";

    private final PlayerId player = new PlayerId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private final RecordingLog log = new RecordingLog();
    private final FakeClock clock = new FakeClock();
    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakeMessenger messenger = new FakeMessenger();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final DomainEventBus events = new DomainEventBus(log);
    private final FakeSkyWorlds worlds = new FakeSkyWorlds(MAIN);
    private final SkyEntries entries = new SkyEntries(new FakeSkyFiles(), log, clock);
    private final List<String> changes = new ArrayList<>();
    private List<CalendarSeason> written = List.of();
    private RuntimeException calendarBroken;
    private boolean ownWorldsBroken;
    private int asked;
    private final FakeSkyTables tables = new FakeSkyTables();
    private final net.ofatech.multiversaltale.fakes.FakeCrops crops = new net.ofatech.multiversaltale.fakes.FakeCrops();
    private Places places;
    private final java.util.Map<String, String> more = new java.util.HashMap<>();
    private SkyRunner runner;
    private ModuleContext context;
    private double atFollow;
    private boolean mayRun;
    private ToDoubleFunction<String> sunStrength;
    private Optional<net.ofatech.multiversaltale.domain.ports.place.SkyTables> offered = Optional.empty();

    @TempDir
    Path folder;

    @BeforeEach
    void setUp() {
        entries.start(tables);
        entries.seasons()
                .add(
                        "multiversaltale",
                        0,
                        new SeasonSet(
                                "multiversaltale:four_seasons",
                                List.of(
                                        season("spring", 1.5),
                                        season("summer", 1),
                                        season("autumn", 1),
                                        season("winter", 0.5))));
        places = Places.withoutOwners(() -> {
            java.util.Map<String, String> sheets = new java.util.HashMap<>(PlaceFiles.shipped());
            sheets.putAll(more);
            return new PlaceFiles(sheets, folder, log).load();
        });
        events.subscribe(
                SeasonChanged.class,
                e -> changes.add(e.world() + " " + e.now().season().id()));
        runner = new SkyRunner(
                entries,
                places,
                world -> {
                    if (ownWorldsBroken) {
                        throw new IllegalStateException("no list of worlds");
                    }
                    return true;
                },
                clocks,
                worlds,
                messenger,
                (who, key) -> key.endsWith("sky.season.begins") ? "{season} {days}" : key,
                (who, permission) -> mayRun,
                events,
                crops);
        SunOffers sun = strength -> {
            sunStrength = strength;
            return () -> sunStrength = null;
        };
        WrittenCalendar calendar = () -> {
            asked++;
            if (calendarBroken != null) {
                throw calendarBroken;
            }
            return written;
        };
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                if (capability == SunOffers.class) {
                    return Optional.of(capability.cast(sun));
                }
                if (capability == PlaceSettings.class) {
                    return Optional.of(capability.cast(settings));
                }
                if (capability == net.ofatech.multiversaltale.domain.ports.place.SkyTables.class) {
                    return offered.map(capability::cast);
                }
                return capability == WrittenCalendar.class ? Optional.of(capability.cast(calendar)) : Optional.empty();
            }
        };
        context = new ModuleContext(capabilities, null, events, scheduler, log);
        clocks.times.put(MAIN, SkyModel.time(0.5));
        clocks.main = SkyModel.time(0.5);
        worlds.players.put(MAIN, List.of(player));
        settings.yearDays = 8;
        crops.onFollow = growth -> atFollow = growth.of(MAIN, 0);
        runner.start(context);
    }

    @Test
    void theSeasonsAreThereAtOnceEvenIfThisStartsBeforeTheOtherSkyModule() {
        runner.shutdown();
        entries.stop();
        entries.seasons()
                .add(
                        "multiversaltale",
                        0,
                        new SeasonSet("multiversaltale:four_seasons", List.of(season("spring", 1.5))));
        offered = Optional.of(new FakeSkyTables());
        atFollow = 0;

        runner.start(context);

        assertThat(atFollow).isEqualTo(1.5);
        FakeSkyTables late = new FakeSkyTables();
        entries.start(late);
        assertThat(late.seasons().all()).isEmpty();
    }

    private static Season season(String id, double crops) {
        return new Season(id, "test." + id, 1, crops);
    }

    private void at(double day) {
        clocks.main = SkyModel.time(day);
        scheduler.runAll();
    }

    private String moon() {
        return places.get("multiversaltale:moon").orElseThrow().worldName();
    }

    @Test
    void theSunIsAsStrongAsThePlacesSheetSays() {
        assertThat(sunStrength.applyAsDouble(MAIN)).isEqualTo(1);
        assertThat(sunStrength.applyAsDouble("a_world_of_nobody")).isEqualTo(1);
        assertThat(sunStrength.applyAsDouble(moon())).isEqualTo(1);
        assertThat(sunStrength.applyAsDouble(world("multiversaltale:open_space")))
                .isEqualTo(1);
        assertThat(sunStrength.applyAsDouble(world("multiversaltale:mars"))).isCloseTo(0.43, within(0.001));

        runner.shutdown();

        assertThat(sunStrength).isNull();
    }

    @Test
    void ourSolarEclipseDimsTheMainWorldAndOnlyWhileItRuns() {
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:eclipse", "test", SkyMoment.SOLAR_ECLIPSE)
                                .weather("MT_Test")
                                .build());
        // Hytale's own year, in which eclipses are known to come.
        settings.yearDays = 0;
        at(1);
        double start = SkyModel.days(runner.next(MAIN, "test:eclipse").orElseThrow());
        ToDoubleFunction<String> sun = sunStrength;
        double weakest = 1;
        at(start - 0.01);
        assertThat(sun.applyAsDouble(MAIN)).isEqualTo(1);
        for (double day = start; day < start + 0.2; day += 0.001) {
            at(day);
            weakest = Math.min(weakest, sun.applyAsDouble(MAIN));
            assertThat(sun.applyAsDouble(moon())).isEqualTo(1);
        }
        assertThat(weakest).isGreaterThan(0).isLessThan(1);
        assertThat(sun.applyAsDouble(MAIN)).isEqualTo(1);
    }

    private String world(String place) {
        return places.get(place).orElseThrow().worldName();
    }

    @Test
    void anEclipseStartedByHandDimsOverItsOwnLength() {
        mayRun = true;
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:eclipse", "test", SkyMoment.SOLAR_ECLIPSE)
                                .weather("MT_Test")
                                .minutes(144)
                                .build());
        // No real eclipse is near the first day.
        at(1);
        assertThat(runner.start(player, MAIN, "test:eclipse").isSuccess()).isTrue();
        ToDoubleFunction<String> sun = sunStrength;

        at(1);
        assertThat(sun.applyAsDouble(MAIN)).isCloseTo(1, within(0.001));
        at(1.01);
        double early = sun.applyAsDouble(MAIN);
        at(1.05);
        double middle = sun.applyAsDouble(MAIN);
        // The Moon looks a little smaller than the Sun, so a central eclipse leaves a ring.
        assertThat(middle).isBetween(0.001, 0.1);
        assertThat(early).isBetween(middle + 0.1, 0.9);
        at(1.0999);
        assertThat(sun.applyAsDouble(MAIN)).isCloseTo(1, within(0.01));
        at(1.11);
        assertThat(sun.applyAsDouble(MAIN)).isEqualTo(1);
    }

    @Test
    void theMainWorldHasASeasonAndTheMoonNone() {
        at(2.5);
        clocks.times.put(moon(), SkyModel.time(2.5));

        assertThat(runner.season(MAIN))
                .contains(new SeasonNow("multiversaltale:four_seasons", season("summer", 1), 1, 1, 3, 1));
        assertThat(runner.season(moon())).isEmpty();
        assertThat(runner.season("some_other_world")).isEmpty();
        assertThat(runner.growth(moon(), 2)).isEqualTo(1);
    }

    @Test
    void otherModsAskTheSeasonThroughTheApiAndGetTheOneThatRuns() {
        at(2.5);
        SkyService api = new SkyService(entries, runner);

        assertThat(api.season(MAIN))
                .contains(new SeasonNow("multiversaltale:four_seasons", season("summer", 1), 1, 1, 3, 1));
        assertThat(api.season("some_other_world")).isEmpty();
    }

    @Test
    void aTiltedPlaceOfOursHasNoSeasonsWithoutASet() throws java.io.IOException {
        tiltTheMoon("");

        at(3.5);

        assertThat(runner.season(moon())).isEmpty();
        assertThat(log.lines)
                .filteredOn(line -> line.contains("multiversaltale:moon") && line.contains("seasons"))
                .isEmpty();
    }

    @Test
    void anotherModsTiltedPlaceWithoutASeasonSetIsNamedInTheLogOnce() throws java.io.IOException {
        more.put(
                "rock.json",
                PlaceFiles.shipped()
                        .get("moon.json")
                        .replace("multiversaltale:moon", "test:rock")
                        .replaceFirst(
                                "\"axisTilt\"\\s*:\\s*\\{[^}]*}",
                                "\"axisTilt\": { \"value\": 25, \"unit\": \"degrees\", \"source\": \"nssdc-moon\" }"));
        places.reload();
        assertThat(places.get("test:rock")).as(places.problems().toString()).isPresent();

        at(2.5);
        at(3.5);

        assertThat(log.lines).filteredOn(line -> line.contains("test:rock")).hasSize(1);
    }

    @Test
    void aPlaceThatNamesASeasonSetHasSeasons() throws java.io.IOException {
        tiltTheMoon(", \"seasons\": \"multiversaltale:four_seasons\"");

        assertThat(runner.season(moon())).isPresent();
    }

    @Test
    void aPlaceThatNamesAnAddedSeasonSetHasSeasonsAndLosesThemWhenClosed() throws java.io.IOException {
        SeasonSet set = new SeasonSet("mymod:set", List.of(season("mild", 1.0), season("harsh", 0.5)));
        SkyService api = new SkyService(entries, runner);
        Subscription handle = api.addSeasons("mymod", 0, set);
        tiltTheMoon(", \"seasons\": \"mymod:set\"");

        assertThat(api.season(moon())).isPresent();
        SeasonNow now = api.season(moon()).orElseThrow();
        assertThat(now.season().id()).isEqualTo("mild");
        assertThat(now.dayOfYear()).isEqualTo(3);

        handle.close();
        assertThat(api.season(moon())).isEmpty();
    }

    private void tiltTheMoon(String more) throws java.io.IOException {
        java.nio.file.Files.writeString(
                folder.resolve("moon.json"),
                "{ \"axisTilt\": { \"value\": 25, \"unit\": \"degrees\", \"source\": \"nssdc-moon\" }" + more + " }");
        places.reload();
        at(2.5);
        clocks.times.put(moon(), SkyModel.time(2.5));
        at(2.5);
    }

    @Test
    void cropsGrowByTheSeasonsThatPassed() {
        at(3);
        assertThat(runner.growth(MAIN, 2)).isCloseTo(1.25, within(1e-9));

        at(6.5);
        assertThat(runner.growth(MAIN, 0)).isCloseTo(0.5, within(1e-9));
    }

    @Test
    void cropsFollowTheSeasonsOnlyWhileBothSwitchesAreOn() {
        settings.seasonCrops = false;
        at(6.5);
        assertThat(runner.growth(MAIN, 1)).isEqualTo(1);
        assertThat(runner.season(MAIN)).isPresent();

        settings.seasonCrops = true;
        settings.seasons = false;
        at(6.5);
        assertThat(runner.growth(MAIN, 1)).isEqualTo(1);
        assertThat(runner.season(MAIN)).isEmpty();
    }

    @Test
    void withRealismOffThereIsNoSeason() {
        settings.realism = Realism.OFF;
        at(6.5);

        assertThat(runner.season(MAIN)).isEmpty();
        assertThat(runner.growth(MAIN, 1)).isEqualTo(1);
    }

    @Test
    void withNoSeasonSetCropsGrowAsInPlainHytale() {
        entries.stop();
        at(6.5);

        assertThat(runner.season(MAIN)).isEmpty();
        assertThat(runner.growth(MAIN, 1)).isEqualTo(1);
    }

    @Test
    void aSeasonNowTellsTheDayOfTheYearAndTheYear() {
        // The year of these settings has 8 days.
        at(7.5);
        assertThat(runner.season(MAIN).orElseThrow())
                .extracting(SeasonNow::dayOfYear, SeasonNow::year)
                .containsExactly(8, 1L);
        at(8.5);
        assertThat(runner.season(MAIN).orElseThrow())
                .extracting(SeasonNow::dayOfYear, SeasonNow::year)
                .containsExactly(1, 2L);

        // A year another mod wrote is as long as its seasons together.
        written = List.of(new CalendarSeason("Winter", 5), new CalendarSeason("Harvest", 5));
        at(27.5);
        assertThat(runner.season(MAIN).orElseThrow())
                .extracting(SeasonNow::dayOfYear, SeasonNow::year)
                .containsExactly(8, 3L);
    }

    @Test
    void aWrittenCalendarWinsInTheMainWorld() {
        written = List.of(new CalendarSeason("Winter", 5), new CalendarSeason("Harvest", 5));
        at(10);
        assertThat(runner.growth(MAIN, 10)).isCloseTo(0.75, within(1e-9));
        at(6.5);

        assertThat(runner.season(MAIN).orElseThrow().season().name()).isEqualTo("Harvest");

        written = List.of();
        at(6.5);
        assertThat(runner.season(MAIN).orElseThrow().season().id()).isEqualTo("winter");
    }

    @Test
    void aCropLoadedBeforeTheFirstLookAlreadyKnowsItsSeason() {
        assertThat(runner.growth(MAIN, 0)).isEqualTo(1.5);
    }

    @Test
    void aTimeSetBackOrAnUnknownOneLeavesHytalesGrowthAlone() {
        at(0.5);

        assertThat(runner.growth(MAIN, -1)).isEqualTo(1);
        assertThat(runner.growth(MAIN, Double.NaN)).isEqualTo(1);

        clocks.main = null;
        assertThat(runner.growth(MAIN, 0)).isEqualTo(1);
    }

    @Test
    void hytalesGrowthFollowsUsOnlyWhileWeRun() {
        net.ofatech.multiversaltale.domain.ports.game.Crops.Growth growth = crops.followed.orElseThrow();
        assertThat(growth.of(MAIN, 0)).isEqualTo(1.5);

        runner.shutdown();

        assertThat(crops.released).isTrue();
        assertThat(growth.of(MAIN, 0)).isEqualTo(1);
    }

    @Test
    void aNewSeasonIsToldOnce() {
        at(1.5);
        assertThat(changes).isEmpty();
        assertThat(messenger.textsTo(player)).isEmpty();

        at(2.1);
        at(2.2);

        assertThat(changes).containsExactly(MAIN + " summer");
        assertThat(messenger.textsTo(player)).containsExactly("test.summer 2 multiversaltale.sky.season.same");
    }

    @Test
    void withNoticesOffTheSeasonStillChanges() {
        settings.skyNotices = false;
        at(1.5);
        at(2.1);

        assertThat(changes).containsExactly(MAIN + " summer");
        assertThat(messenger.textsTo(player)).isEmpty();
    }

    @Test
    void aCalendarThatFailsKeepsItsLastAnswerAndIsLoggedOnce() {
        written = List.of(new CalendarSeason("Winter", 5), new CalendarSeason("Harvest", 5));
        at(6.5);
        changes.clear();
        calendarBroken = new IllegalStateException("broken");

        at(6.6);
        at(6.7);

        assertThat(runner.season(MAIN).orElseThrow().season().name()).isEqualTo("Harvest");
        assertThat(changes).isEmpty();
        assertThat(log.lines).filteredOn(line -> line.contains("calendar")).hasSize(1);
    }

    @Test
    void aCalendarThatAnswersNullIsAnError() {
        written = List.of(new CalendarSeason("Winter", 5), new CalendarSeason("Harvest", 5));
        at(6.5);
        written = null;

        at(6.6);

        assertThat(runner.season(MAIN).orElseThrow().season().name()).isEqualTo("Harvest");
    }

    @Test
    void aCalendarTakenAwayFallsBackWithoutChat() {
        written = List.of(new CalendarSeason("Harvest", 100));
        at(2.1);
        written = List.of();

        at(2.2);

        assertThat(changes).containsExactly(MAIN + " summer");
        assertThat(messenger.textsTo(player)).isEmpty();
    }

    @Test
    void aJumpIntoTheMiddleOfASeasonIsNotToldAsItsBeginning() {
        at(1.5);

        at(3.5);

        assertThat(changes).containsExactly(MAIN + " summer");
        assertThat(messenger.textsTo(player)).isEmpty();
    }

    @Test
    void onRealTheSeasonsUseTheSameYearAsTheOrbit() {
        settings.realism = Realism.REAL;

        at(2.5);

        assertThat(runner.season(MAIN).orElseThrow().season().id()).isEqualTo("spring");
    }

    @Test
    void questionsUseTheCalendarAnswerOfTheLastTurn() {
        written = List.of(new CalendarSeason("Winter", 5), new CalendarSeason("Harvest", 5));
        at(6.5);
        int before = asked;
        written = List.of();

        assertThat(runner.season(MAIN).orElseThrow().season().name()).isEqualTo("Harvest");
        runner.sight(MAIN);
        runner.growth(MAIN, 1);

        assertThat(asked).isEqualTo(before);
    }

    @Test
    void workAlreadyQueuedRunsWhenAPartOfTheTurnThrows() {
        at(1.5);
        ownWorldsBroken = true;

        at(2.1);

        assertThat(changes).containsExactly(MAIN + " summer");
    }

    @Test
    void whatWasQueuedBeforeAnUnexpectedErrorStillRuns() {
        List<String> moon = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.MoonPhaseChanged.class, e -> moon.add("changed"));
        at(1.5);
        worlds.mainBroken = true;

        at(4.5);

        assertThat(moon).containsExactly("changed");
    }

    @Test
    void eventsThatCannotBeReadDoNotStopTheSeasons() {
        at(1.5);
        tables.broken = true;
        clock.now = clock.now.plusSeconds(11);

        at(2.1);

        assertThat(changes).containsExactly(MAIN + " summer");
    }

    @Test
    void theOtherCalendarIsAskedAtStartAndNeverByGrowth() {
        assertThat(asked).as("at start").isOne();

        runner.growth(MAIN, 1);
        runner.growth("MT_Somewhere", 1);

        assertThat(asked).isOne();
    }

    @Test
    void aWorldThatKeepsFailingIsLoggedOnceAMinute() {
        ownWorldsBroken = true;
        at(1);
        long first = log.lines.stream().filter(line -> line.startsWith("ERROR")).count();
        at(1.1);
        assertThat(log.lines.stream().filter(line -> line.startsWith("ERROR")).count())
                .isEqualTo(first);

        ownWorldsBroken = false;
        at(1.2);
        ownWorldsBroken = true;
        at(1.3);
        at(1.4);

        assertThat(first).isPositive();
        assertThat(log.lines.stream().filter(line -> line.startsWith("ERROR")).count())
                .isEqualTo(first);
    }

    @Test
    void cropsThatCatchUpAsSoonAsWeFollowThemHaveTheirSeason() {
        assertThat(atFollow).isEqualTo(1.5);
    }

    @Test
    void theMainWorldHasItsSeasonEvenIfItIsNotThereYetAtStart() {
        runner.shutdown();
        worlds.mainUnloaded = true;
        runner.start(context);
        worlds.mainUnloaded = false;

        assertThat(runner.growth(MAIN, 0)).isEqualTo(1.5);
    }

    @Test
    void growthDoesNotWaitForTheListOfSeasonSetsNorTheRunner() throws Exception {
        java.util.concurrent.atomic.AtomicReference<Double> answer =
                new java.util.concurrent.atomic.AtomicReference<>();
        Thread world = new Thread(() -> answer.set(runner.growth(MAIN, 0)));
        synchronized (entries.seasons()) {
            // Our own lock is held by the one asking here, so another thread cannot have it.
            synchronized (runner) {
                world.start();
                world.join(2000);
            }
            assertThat(answer.get()).isEqualTo(1.5);
        }
        world.join();
        synchronized (entries.seasons()) {
            Thread unknown = new Thread(() -> answer.set(runner.growth("lobby", 0)));
            unknown.start();
            unknown.join(2000);
            assertThat(answer.get()).isEqualTo(1);
        }
    }

    @Test
    void noWorldGrowsAsAnUnknownOne() {
        at(3);

        assertThat(runner.growth(null, 2))
                .isEqualTo(runner.growth("some_other_world", 2))
                .isEqualTo(1);
    }

    @Test
    void growthAsksNoOtherMod() {
        at(3);
        settings.seasonCropsAsked = 0;

        runner.growth(MAIN, 2);
        runner.growth(MAIN, 2);

        assertThat(settings.seasonCropsAsked).isZero();
    }

    @Test
    void aCropRuleThatCannotBeFollowedDoesNotStopTheSky() {
        runner.shutdown();
        crops.onFollow = growth -> {
            throw new NoClassDefFoundError("com/example/Crops");
        };

        runner.start(context);
        at(3);

        assertThat(runner.season(MAIN)).isPresent();
    }
}
