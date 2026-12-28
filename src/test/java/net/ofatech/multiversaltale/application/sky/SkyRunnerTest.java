package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.api.SkyApi;
import net.ofatech.multiversaltale.api.SkyEventHandle;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.MoonPhaseChanged;
import net.ofatech.multiversaltale.domain.event.SkyEventEnded;
import net.ofatech.multiversaltale.domain.event.SkyEventStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.event.WorldWeatherChanged;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.Season;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.model.sky.WeatherNow;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.SkyHistory;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeSkyFiles;
import net.ofatech.multiversaltale.fakes.FakeSkyTables;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SkyRunnerTest {

    private ModuleContext context;

    private static final String MAIN = "default";
    private static final String WEATHER = "MT_Test";

    private final PlayerId admin = new PlayerId(java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private final PlayerId guest = new PlayerId(java.util.UUID.fromString("00000000-0000-0000-0000-000000000002"));
    private final RecordingLog log = new RecordingLog();
    private final FakeClock clock = new FakeClock();
    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakeMessenger messenger = new FakeMessenger();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final DomainEventBus events = new DomainEventBus(log);
    private final FakeSkyWorlds worlds =
            new FakeSkyWorlds(MAIN, WEATHER, "MT_Other", "Admins_Rain", "Saved_Snow", "weather");
    private final SkyEntries entries = new SkyEntries(new FakeSkyFiles(), log, clock);
    private final List<String> said = new ArrayList<>();
    private final List<String> recorded = new ArrayList<>();
    private final net.ofatech.multiversaltale.fakes.FakeCrops crops = new net.ofatech.multiversaltale.fakes.FakeCrops();
    private SkyRunner runner;
    private SkyService api;
    private Places places;
    private final List<PlaceSheet> sheets = new ArrayList<>(List.of(sheet("test:one"), sheet("test:two")));
    private Predicate<String> made = world -> true;

    /** A second runner fed by real ControlCoreSettings over a fake SettingsApi; a test changes a saved value through stored. */
    private RealPlaceSettings real;

    private SkyRunner realRunner;
    private FakeScheduler realScheduler;

    /** Starts a sky runner whose PlaceSettings is the real ControlCoreSettings, reusing this test's fixtures. */
    private void realStart() {
        real = new RealPlaceSettings();
        realScheduler = new FakeScheduler();
        Capabilities realCapabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                if (capability == PlaceSettings.class) {
                    return Optional.of(capability.cast(real.settings));
                }
                return Optional.empty();
            }
        };
        ModuleContext realContext = new ModuleContext(realCapabilities, null, events, realScheduler, log);
        realRunner = new SkyRunner(
                entries,
                places,
                world -> made.test(world),
                clocks,
                worlds,
                messenger,
                (player, key) -> key.endsWith("sky.soon") || key.endsWith("sky.hidden") ? key + " {event}" : key,
                (player, permission) -> player.equals(admin) && permission.equals(SkyRunner.RUN),
                events,
                crops);
        realRunner.start(realContext);
    }

    /** Advances the clock and runs exactly this real runner's turn once. */
    private void realAt(double day) {
        clocks.main = SkyModel.time(day);
        realScheduler.runAll();
    }

    @BeforeEach
    void setUp() {
        entries.start(new FakeSkyTables());
        entries.seasons()
                .add(
                        "multiversaltale",
                        0,
                        new SeasonSet(
                                "multiversaltale:four_seasons",
                                List.of(
                                        new Season("spring", "Spring", 1.5, 2),
                                        new Season("summer", "Summer", 1, 1),
                                        new Season("autumn", "Autumn", 1, 1),
                                        new Season("winter", "Winter", 0.5, 0.5))));
        places = Places.withoutOwners(() -> new PlaceCatalog(
                sheets,
                List.of(
                        new SkyBody(
                                "multiversaltale:sun",
                                "sun",
                                new Fact.Known<>(696_340.0, "", Optional.empty()),
                                new Fact.Unknown<>("no source"),
                                Optional.empty(),
                                Optional.empty(),
                                Map.of(),
                                SkyBody.Surface.UNKNOWN,
                                Optional.empty()),
                        new SkyBody(
                                SkyEvent.MAIN_WORLD,
                                "earth",
                                new Fact.Known<>(6_371.0, "", Optional.empty()),
                                new Fact.Unknown<>("no source"),
                                Optional.of(new Orbit(
                                        "multiversaltale:sun",
                                        new Fact.Known<>(149_600_000.0, "", Optional.empty()),
                                        new Fact.Unknown<>("no source"),
                                        new Fact.Unknown<>("no source"),
                                        false)),
                                Optional.of("multiversaltale:four_seasons"),
                                Map.of(),
                                SkyBody.Surface.UNKNOWN,
                                Optional.empty()),
                        new SkyBody(
                                "multiversaltale:moon",
                                "moon",
                                new Fact.Known<>(1_737.0, "", Optional.empty()),
                                new Fact.Unknown<>("no source"),
                                Optional.of(new Orbit(
                                        SkyEvent.MAIN_WORLD,
                                        new Fact.Known<>(384_400.0, "", Optional.empty()),
                                        new Fact.Unknown<>("no source"),
                                        new Fact.Known<>(5.0, "", Optional.empty()),
                                        false)),
                                Optional.empty(),
                                Map.of(),
                                SkyBody.Surface.UNKNOWN,
                                Optional.empty())),
                List.of()));
        events.subscribe(SkyEventStarted.class, e -> said.add("+" + e.event().id() + (e.byHand() ? " by hand" : "")));
        events.subscribe(SkyEventEnded.class, e -> said.add("-" + e.event().id() + " " + e.why()));
        runner = new SkyRunner(
                entries,
                places,
                world -> made.test(world),
                clocks,
                worlds,
                messenger,
                (player, key) -> key.endsWith("sky.soon") || key.endsWith("sky.hidden") ? key + " {event}" : key,
                (player, permission) -> player.equals(admin) && permission.equals(SkyRunner.RUN),
                events,
                crops);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                if (capability == SkyHistory.class) {
                    SkyHistory history = new SkyHistory() {
                        @Override
                        public void started(PlayerId player, String world, String event) {
                            recorded.add("started " + player.equals(admin) + " " + world + " " + event);
                        }

                        @Override
                        public void stopped(PlayerId player, String world, String event) {
                            recorded.add("stopped " + player.equals(admin) + " " + world + " " + event);
                        }
                    };
                    return Optional.of(capability.cast(history));
                }
                return capability == PlaceSettings.class ? Optional.of(capability.cast(settings)) : Optional.empty();
            }
        };
        context = new ModuleContext(capabilities, null, events, scheduler, log);
        runner.start(context);
        clocks.times.put(MAIN, SkyModel.time(2.5));
        worlds.players.put(MAIN, List.of(admin));
        api = new SkyService(entries, runner);
    }

    private void at(double day) {
        clocks.main = SkyModel.time(day);
        scheduler.runAll();
    }

    /** A night event: the night of day 3 runs from 2.8 to 3.2. */
    private Subscription night(String id, String weather) {
        SkyEvent.Builder event = SkyEvent.builder(id, id, SkyMoment.NIGHT).weather(weather);
        return entries.events().add("test", 0, event.build());
    }

    private SkyEvent handOnly(String id) {
        return SkyEvent.builder(id, id, SkyMoment.NEVER)
                .minutes(60)
                .weather(WEATHER)
                .build();
    }

    @Test
    void aModStartsAndStopsItsOwnEvent() {
        SkyEvent event = handOnly("test:a");
        entries.events().add("test", 0, event);
        at(2.4);

        assertThat(runner.startOwn(event, MAIN).isSuccess()).isTrue();
        assertThat(runner.startOwn(event, MAIN).isSuccess()).isTrue();
        at(2.41);
        assertThat(worlds.forced).containsEntry(MAIN, WEATHER);
        assertThat(runner.stopOwn(event, MAIN).isSuccess()).isTrue();
        at(2.42);

        assertThat(said).containsExactly("+test:a by hand", "-test:a STOPPED");
        assertThat(settings.offeredEvents).containsExactly("test test:a");
    }

    @Test
    void aModStartsAndStopsItsOwnEventThroughTheApi() {
        SkyApi api = new SkyService(entries, runner);
        SkyEvent event = handOnly("test:api");
        at(2.4);

        SkyEventHandle handle = api.addEvent("mymod", 0, event);

        assertThat(handle.start(MAIN).isSuccess()).isTrue();
        at(2.41);
        assertThat(worlds.forced).containsEntry(MAIN, WEATHER);
        assertThat(said).containsExactly("+test:api by hand");

        assertThat(handle.stop(MAIN).isSuccess()).isTrue();
        at(2.42);
        assertThat(said).containsExactly("+test:api by hand", "-test:api STOPPED");

        handle.close();
        assertThat(handle.start(MAIN).isSuccess()).isFalse();
    }

    @Test
    void aModAddsAnEventFromTextThroughTheApiAndClosesIt() {
        at(2.4);
        SkyEventHandle handle = api.addEvent(
                "mymod", 0, "{ \"id\": \"mymod:text_event\", \"name\": \"Text event\", \"when\": \"night\" }");
        assertThat(handle.start(MAIN).isSuccess()).isTrue();
        at(2.41);
        assertThat(said).contains("+mymod:text_event by hand");

        handle.close();
        assertThat(handle.start(MAIN).isSuccess()).isFalse();
    }

    @Test
    void anUnknownWorldIsRefusedThroughTheApi() {
        SkyApi api = new SkyService(entries, runner);
        SkyEvent event = handOnly("test:api2");
        at(2.4);

        SkyEventHandle handle = api.addEvent("mymod", 0, event);

        assertThat(handle.start(MAIN).isSuccess()).isTrue();
        at(2.41);
        assertThat(handle.start("no such world").isSuccess()).isFalse();
        assertThat(said).containsExactly("+test:api2 by hand");
    }

    @Test
    void startingAgainDoesNotMakeTheRunLonger() {
        SkyEvent event = handOnly("test:a");
        entries.events().add("test", 0, event);
        at(2.4);
        runner.startOwn(event, MAIN);
        at(2.43);
        runner.startOwn(event, MAIN);
        at(2.45);

        assertThat(said).containsExactly("+test:a by hand", "-test:a OVER");
    }

    @Test
    void aModCannotStartAnEventThatIsOffOrNotItsOwn() {
        SkyEvent mine = handOnly("test:a");
        entries.events().add("test", 0, mine);
        at(2.4);

        settings.offEvents.add("test:a");
        assertThat(runner.startOwn(mine, MAIN).error().code()).isEqualTo("Sky.SwitchedOff");
        settings.offEvents.clear();
        settings.skyEvents = false;
        assertThat(runner.startOwn(mine, MAIN).isSuccess()).isFalse();
        settings.skyEvents = true;
        entries.events().add("other", 1, handOnly("test:a"));
        assertThat(runner.startOwn(mine, MAIN).isSuccess()).isFalse();
        at(2.5);

        assertThat(said).isEmpty();
    }

    @Test
    void anAdminWhoLowersAModsEventLeavesItTheModsAndOneThatGivesWay() {
        SkyEvent mine = SkyEvent.builder("test:a", "a", SkyMoment.NEVER)
                .minutes(60)
                .weather(WEATHER)
                .rank(50)
                .build();
        entries.events().add("test", 0, mine);
        entries.events()
                .change(List.of(new net.ofatech.multiversaltale.domain.model.sky.EntryChange<>(
                        "a.json",
                        "test:a",
                        before -> SkyEvent.builder("test:a", "a", SkyMoment.NEVER)
                                .minutes(60)
                                .weather(WEATHER)
                                .rank(-50)
                                .build())));
        at(2.4);

        assertThat(runner.startOwn(mine, MAIN).isSuccess()).isTrue();
        at(2.41);

        assertThat(said).containsExactly("+test:a by hand");
        assertThat(settings.offeredEvents).containsExactly("test test:a");
        assertThat(entries.events().find("test:a").orElseThrow().rank()).isEqualTo(-50);
    }

    @Test
    void anEventSwitchedOffDoesNotComeAndGoesWhenItIsSwitchedOffWhileRunning() {
        night("test:a", WEATHER);
        at(3.0);
        settings.offEvents.add("test:a");
        at(3.01);
        at(4.0);

        assertThat(said).containsExactly("+test:a", "-test:a STOPPED");
        assertThat(api.next(MAIN, "test:a")).isEmpty();
        assertThat(api.forecast(MAIN, 10)).isEmpty();
    }

    @Test
    void theForecastHoldsAsManyDaysAsAskedAndAHundredAtMost() {
        night("test:a", WEATHER);

        at(2.5);
        assertThat(api.forecast(MAIN, 3)).hasSize(3);
        assertThat(api.forecast(MAIN, 5000)).hasSize(100);
        assertThat(api.forecast("nowhere", 3)).isEmpty();
    }

    @Test
    void skyServiceSaysTheWeatherOfTheWorld() {
        worlds.open.add(MAIN);
        night("test:a", WEATHER);
        assertThat(api.weather(MAIN)).isEmpty();

        at(2.5);
        assertThat(api.weather(MAIN)).contains(new WeatherNow(Optional.empty(), Optional.empty()));

        at(3.0);
        assertThat(api.weather(MAIN)).contains(new WeatherNow(Optional.of(WEATHER), Optional.of("test:a")));
        assertThat(api.weather("nowhere")).isEmpty();
    }

    @Test
    void whoHearsOfAnEventIsToldSinceWhenThisRunGoes() {
        night("test:a", WEATHER);
        List<java.time.LocalDateTime> since = new ArrayList<>();
        events.subscribe(SkyEventStarted.class, e -> since.add(e.since()));

        at(3.0);
        runner.shutdown();
        runner.start(context);
        at(3.1);

        assertThat(since).containsExactly(SkyModel.time(2.8), SkyModel.time(2.8));
    }

    @Test
    void anEventShowsItsWeatherAndPutsItBack() {
        night("test:a", WEATHER);

        at(3.0);
        assertThat(worlds.forced).containsEntry(MAIN, WEATHER);
        at(3.01);
        at(3.3);

        assertThat(worlds.forced).doesNotContainKey(MAIN);
        assertThat(said).containsExactly("+test:a", "-test:a OVER");
        assertThat(worlds.forces).isEqualTo(2);
    }

    @Test
    void aFixedWeatherStaysAndPlayersHearThatTheEventIsHidden() {
        night("test:a", WEATHER);
        worlds.forced.put(MAIN, "Admins_Rain");

        at(3.0);
        at(3.3);

        assertThat(worlds.forced).containsEntry(MAIN, "Admins_Rain");
        assertThat(worlds.forces).isZero();
        assertThat(messenger.textsTo(admin)).containsExactly("multiversaltale.sky.hidden test:a");
        assertThat(said).containsExactly("+test:a", "-test:a OVER");
    }

    @Test
    void aWeatherSetWhileTheEventRunsIsNotOverwritten() {
        night("test:a", WEATHER);
        at(3.0);

        worlds.forced.put(MAIN, "Admins_Rain");
        at(3.1);
        at(3.3);

        assertThat(worlds.forced).containsEntry(MAIN, "Admins_Rain");
    }

    @Test
    void afterwardsTheWorldHasTheWeatherOfItsConfigurationAgain() {
        night("test:a", WEATHER);
        at(3.0);

        worlds.configured.put(MAIN, "Saved_Snow");
        at(3.3);

        assertThat(worlds.forced).containsEntry(MAIN, "Saved_Snow");
    }

    @Test
    void anEventThatTakesOverShowsItsOwnWeather() {
        night("test:a", WEATHER);
        at(3.0);

        SkyEvent louder = SkyEvent.builder("test:b", "test:b", SkyMoment.NIGHT)
                .weather("MT_Other")
                .rank(5)
                .build();
        entries.events().add("test", 0, louder);
        at(3.1);

        assertThat(worlds.forced).containsEntry(MAIN, "MT_Other");
        assertThat(said).containsExactly("+test:a", "-test:a REPLACED", "+test:b");
    }

    @Test
    void aWeatherTheGameDoesNotHaveIsLoggedOnceAndTheEventStillRuns() {
        night("test:a", "Gone");

        at(3.0);
        at(4.0);

        assertThat(worlds.forces).isZero();
        assertThat(said).startsWith("+test:a", "-test:a OVER", "+test:a");
        assertThat(log.lines.stream().filter(line -> line.contains("Gone"))).hasSize(1);
    }

    @Test
    void takingTheEntryOutPutsTheWeatherBack() {
        Subscription added = night("test:a", WEATHER);
        at(3.0);

        added.close();
        at(3.01);

        assertThat(worlds.forced).doesNotContainKey(MAIN);
        assertThat(said).containsExactly("+test:a", "-test:a STOPPED");
    }

    @Test
    void stoppingTheModPutsTheWeatherBack() {
        night("test:a", WEATHER);
        at(3.0);

        runner.shutdown();

        assertThat(worlds.forced).doesNotContainKey(MAIN);
    }

    @Test
    void stoppingTheModGivesBackTheWeatherOfTheConfiguration() {
        night("test:a", WEATHER);
        at(3.0);
        worlds.configured.put(MAIN, "Saved_Snow");

        runner.shutdown();

        assertThat(worlds.forced).containsEntry(MAIN, "Saved_Snow");
    }

    @Test
    void theWeatherIsPutBackEvenIfCropGrowthCannotBeGivenBack() {
        night("test:a", WEATHER);
        at(3.0);
        crops.broken = new NoClassDefFoundError("com/hypixel/Gone");

        runner.shutdown();

        assertThat(worlds.forced).doesNotContainKey(MAIN);
    }

    @Test
    void aWeatherThatCannotBeTakenBackAtTheStopIsTriedAgain() {
        night("test:a", WEATHER);
        at(3.0);
        worlds.onForce = () -> {
            throw new IllegalStateException("closing");
        };

        runner.shutdown();

        assertThat(worlds.forced).doesNotContainKey(MAIN);
    }

    @Test
    void switchedOffEndsTheEventAndStartsNone() {
        night("test:a", WEATHER);
        at(3.0);

        settings.skyEvents = false;
        at(3.01);

        assertThat(worlds.forced).doesNotContainKey(MAIN);
        assertThat(said).containsExactly("+test:a", "-test:a STOPPED");
        assertThat(runner.start(admin, MAIN, "test:a").isFailure()).isTrue();
    }

    @Test
    void changingTheMonthOrTheYearLeavesARunningEventRunningOnce() {
        night("test:a", WEATHER);
        at(3.0);

        settings.yearDays = 40;
        at(3.01);
        settings.moreEclipses = true;
        at(3.02);
        settings.ownMoonPictures = true;
        at(3.03);
        settings.realism = Realism.REAL;
        at(3.04);

        assertThat(said).containsExactly("+test:a");
    }

    @Test
    void withRealismOffNothingHappens() {
        night("test:a", WEATHER);
        settings.realism = Realism.OFF;

        at(3.0);

        assertThat(said).isEmpty();
        assertThat(worlds.forces).isZero();
    }

    @Test
    void anAdminStartsAndStopsByHandAndTheLogSaysWho() {
        SkyService api = new SkyService(entries, runner);
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:hand", "test:hand", SkyMoment.NEVER)
                                .minutes(600)
                                .weather(WEATHER)
                                .build());
        at(2.5);

        assertThat(api.start(admin, MAIN, "test:hand").isSuccess()).isTrue();
        at(2.51);
        assertThat(worlds.forced).containsEntry(MAIN, WEATHER);

        assertThat(api.stop(admin, MAIN).isSuccess()).isTrue();
        at(2.52);

        assertThat(worlds.forced).doesNotContainKey(MAIN);
        assertThat(said).containsExactly("+test:hand by hand", "-test:hand STOPPED");
        assertThat(log.lines.stream().filter(line -> line.contains(admin.toString())))
                .hasSize(2);
    }

    @Test
    void meteorsKeepTheirPaceInRealTimeWhateverTheDayLength() {
        asks(airy("test:one", 0, new PlanetWeather(PlanetWeather.METEORS, 5.43, 60, 1, Optional.empty())));
        for (double daySeconds : new double[] {2880, 1440, 5760}) {
            clocks.mainDaySeconds = daySeconds;

            SkyEvent meteors = runner.events("test_one").stream()
                    .filter(event -> event.id().startsWith(PlanetWeather.METEORS))
                    .findFirst()
                    .orElseThrow();

            assertThat(daySeconds / meteors.chance()).isCloseTo(5.43 * 2880, within(0.001));
        }
    }

    @Test
    void meteorsComeAtMostOnceInAMainWorldDay() {
        // With days this long the real-time pace alone would give almost two showers a day.
        var meteors = new PlanetWeather(PlanetWeather.METEORS, 5.43, 60, 1, Optional.empty());

        assertThat(meteors.inRealTime(10 * 2880).everyDays()).isEqualTo(1);
    }

    @Test
    void aCrashKnowsThatItsMeteorsWereStartedByHand() {
        asks(airy("test:one", 0, new PlanetWeather(PlanetWeather.METEORS, 1, 2 * 1440, 1, Optional.empty())));
        worlds.open.add("test_one");
        clocks.times.put("test_one", SkyModel.time(2.5));
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:hand", "test:hand", SkyMoment.NEVER)
                                .minutes(600)
                                .places("test:one")
                                .kind(PlanetWeather.METEORS)
                                .weather(WEATHER)
                                .build());
        at(2.5);
        assertThat(runner.startedByHand("test_one")).isFalse();

        assertThat(runner.start(admin, "test_one", "test:hand").isSuccess()).isTrue();
        at(2.51);
        assertThat(runner.startedByHand("test_one")).isTrue();

        assertThat(runner.stop(admin, "test_one").isSuccess()).isTrue();
        at(2.52);
        assertThat(runner.startedByHand("test_one")).isFalse();
    }

    @Test
    void whatAPlayerStartsOrStopsIsRecordedAndNothingElse() {
        night("test:a", WEATHER);
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:hand", "test:hand", SkyMoment.NEVER)
                                .minutes(600)
                                .build());
        at(3.0);
        assertThat(recorded).isEmpty();

        runner.start(guest, MAIN, "test:hand");
        runner.stop(guest, MAIN);
        runner.start(admin, MAIN, "test:none");
        assertThat(recorded).isEmpty();

        // Stopped before the next turn shows it: the entry names what was stopped, not what is on show.
        runner.start(admin, MAIN, "test:hand");
        runner.stop(admin, MAIN);
        at(3.01);
        runner.stop(admin, MAIN, "not what is shown");
        runner.stop(admin, MAIN);

        assertThat(recorded)
                .containsExactly(
                        "started true default test:hand",
                        "stopped true default test:hand",
                        "stopped true default test:a");
    }

    @Test
    void withoutTheRightNothingStartsOrStops() {
        night("test:a", WEATHER);
        at(3.0);

        assertThat(runner.start(guest, MAIN, "test:a").isFailure()).isTrue();
        assertThat(runner.stop(guest, MAIN).isFailure()).isTrue();
        at(3.01);

        assertThat(said).containsExactly("+test:a");
    }

    @Test
    void anEventThatIsNotForThisWorldDoesNotStart() {
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:moon", "m", SkyMoment.NIGHT)
                                .places("multiversaltale:moon")
                                .build());
        at(2.5);

        assertThat(runner.start(admin, MAIN, "test:moon").isFailure()).isTrue();
        assertThat(runner.start(admin, "no_such_world", "test:moon").isFailure())
                .isTrue();
        assertThat(runner.start(admin, MAIN, "test:none").isFailure()).isTrue();
        assertThat(runner.stop(admin, MAIN).isFailure()).isTrue();
    }

    @Test
    void playersHearOfAnEventOneGameHourBefore() {
        night("test:a", WEATHER);

        at(2.7);
        assertThat(messenger.textsTo(admin)).isEmpty();
        // One game hour before 2.8 is 2.7583.
        at(2.755);
        assertThat(messenger.textsTo(admin)).isEmpty();
        at(2.762);
        assertThat(messenger.textsTo(admin)).hasSize(1);
        at(2.78);
        at(3.0);

        assertThat(messenger.textsTo(admin)).containsExactly("multiversaltale.sky.soon test:a");
    }

    @Test
    void thereIsNoNoticeWhenNoticesAreOffOrTheEventAsksForNone() {
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:quiet", "q", SkyMoment.NIGHT)
                                .warn(false)
                                .build());
        at(2.77);
        assertThat(messenger.textsTo(admin)).isEmpty();

        night("test:a", WEATHER);
        settings.skyNotices = false;
        at(2.78);

        assertThat(messenger.textsTo(admin)).isEmpty();
    }

    @Test
    void theApiSaysWhatRunsAndUntilWhen() {
        night("test:a", WEATHER);
        assertThat(api.now(MAIN)).isEmpty();

        at(3.0);

        assertThat(api.now(MAIN)).hasValueSatisfying(now -> {
            assertThat(now.event().id()).isEqualTo("test:a");
            assertThat(now.end()).isEqualTo(SkyModel.time(3.2));
            assertThat(now.byHand()).isFalse();
        });
        assertThat(api.now("no_such_world")).isEmpty();
    }

    @Test
    void theApiSaysWhenAnEventComesNext() {
        night("test:a", WEATHER);
        clocks.main = SkyModel.time(3.0);

        assertThat(api.next(MAIN, "test:a")).contains(SkyModel.time(3.8));
        assertThat(api.next(MAIN, "test:none")).isEmpty();
        assertThat(api.next("no_such_world", "test:a")).isEmpty();

        settings.skyEvents = false;
        assertThat(api.next(MAIN, "test:a")).isEmpty();
    }

    @Test
    void theMoonOfTheMainWorldIsTheOneThatIsDrawn() {
        // On 5 days the first full moon is at midnight of day 2.
        clocks.main = SkyModel.time(1.0);

        assertThat(api.moon(MAIN)).hasValueSatisfying(moon -> {
            assertThat(moon.phase()).isEqualTo(MoonPhase.FULL);
            assertThat(moon.lit()).isEqualTo(1);
            assertThat(moon.up()).isTrue();
        });

        clocks.main = SkyModel.time(1.4);
        assertThat(api.moon(MAIN))
                .hasValueSatisfying(moon -> assertThat(moon.up()).isFalse());
    }

    /** Hytale's pictures are drawn whatever the sky events do. */
    @Test
    void theMoonStaysWhenSkyEventsAreOff() {
        clocks.main = SkyModel.time(1.0);
        settings.skyEvents = false;

        assertThat(runner.moon(MAIN)).isPresent();
    }

    @Test
    void otherWorldsHaveNoMoonAndRealismOffGivesNone() {
        clocks.main = SkyModel.time(2.0);

        assertThat(runner.moon("no_such_world")).isEmpty();
        assertThat(runner.nextPhase("no_such_world", MoonPhase.FULL)).isEmpty();

        settings.realism = Realism.OFF;
        assertThat(runner.moon(MAIN)).isEmpty();
        assertThat(runner.nextPhase(MAIN, MoonPhase.FULL)).isEmpty();
    }

    @Test
    void theNextPhaseIsWhenItIsDrawnNext() {
        clocks.main = SkyModel.time(1.0);

        assertThat(api.nextPhase(MAIN, MoonPhase.FULL))
                .hasValueSatisfying(next -> assertThat(SkyModel.days(next)).isBetween(5.0, 6.0));
        assertThat(api.nextPhase("no_such_world", MoonPhase.FULL)).isEmpty();
    }

    @Test
    void eachChangeOfTheDrawnMoonIsToldOnce() {
        List<MoonPhaseChanged> changes = new ArrayList<>();
        events.subscribe(MoonPhaseChanged.class, changes::add);

        for (double day = 1.0; day < 6.0; day += 0.25) {
            at(day);
        }

        assertThat(changes)
                .isNotEmpty()
                .allSatisfy(change -> assertThat(change.after()).isNotEqualTo(change.before()));
        for (int i = 1; i < changes.size(); i++) {
            assertThat(changes.get(i).before()).isEqualTo(changes.get(i - 1).after());
        }
        assertThat(changes.getFirst().before()).isEqualTo(MoonPhase.FULL);
        assertThat(changes.getLast().after()).isEqualTo(MoonPhase.FULL);
    }

    @Test
    void aWorldThatIsNotLoadedIsLeftAlone() {
        night("test:a", WEATHER);
        clocks.times.remove(MAIN);

        at(3.0);

        assertThat(said).isEmpty();
    }

    private void twoPlacesAndTheFirstFails(Runnable failing) {
        for (String place : List.of("one", "two")) {
            entries.events()
                    .add(
                            "test",
                            0,
                            SkyEvent.builder("test:" + place, "test:" + place, SkyMoment.NIGHT)
                                    .weather(WEATHER)
                                    .places("test:" + place)
                                    .build());
        }
        clocks.times.put("test_one", SkyModel.time(2.5));
        clocks.times.put("test_two", SkyModel.time(2.5));
        made = world -> {
            if (world.equals("test_one")) {
                failing.run();
            }
            return true;
        };
    }

    @Test
    void aWorldThatCannotBeFoundDoesNotStopTheNext() {
        twoPlacesAndTheFirstFails(() -> {
            throw new IllegalStateException("broken");
        });

        at(3.0);

        assertThat(worlds.forced).containsEntry("test_two", WEATHER);
    }

    @Test
    void norDoesAnErrorThere() {
        twoPlacesAndTheFirstFails(() -> {
            throw new NoClassDefFoundError("old/Api");
        });

        at(3.0);

        assertThat(worlds.forced).containsEntry("test_two", WEATHER);
    }

    @Test
    void anErrorInQueuedWorkDoesNotStopTheRest() {
        night("test:a", WEATHER);
        worlds.onHandOver = () -> {
            throw new NoClassDefFoundError("old/Api");
        };

        at(3.0);

        assertThat(said).containsExactly("+test:a");
    }

    @Test
    void aWorldThatClosesEndsItsEvent() {
        night("test:a", WEATHER);
        at(3.0);
        clocks.times.remove(MAIN);

        at(3.01);
        at(3.02);

        assertThat(said).containsExactly("+test:a", "-test:a STOPPED");
    }

    @Test
    void aWorldThatClosesAfterItsEventWasOverSaysSo() {
        night("test:a", WEATHER);
        at(3.0);
        clocks.times.remove(MAIN);

        at(3.3);

        assertThat(said).containsExactly("+test:a", "-test:a OVER");
    }

    private void asks(PlaceSheet first) {
        sheets.set(0, first);
        places.reload();
    }

    private static PlaceSheet airy(String id, double pascal, PlanetWeather... asked) {
        PlaceSheet bare = sheet(id);
        return new PlaceSheet(
                id,
                bare.name(),
                bare.terrain(),
                bare.weather(),
                bare.gravity(),
                new Fact.Known<>(pascal, "", Optional.empty()),
                bare.air(),
                bare.temperatureMin(),
                bare.temperatureMax(),
                bare.sunlight(),
                bare.dayLength(),
                bare.radiation(),
                false,
                List.of(),
                Map.of(),
                bare.airDensity(),
                List.of(asked));
    }

    /** Every day, all day long, so that any moment shows it. */
    private static PlanetWeather daily(String kind) {
        return new PlanetWeather(kind, 1, 2 * 1440, 1, Optional.of(WEATHER));
    }

    @Test
    void aPlacesSheetBringsItsStorm() {
        asks(airy("test:one", 600, daily(PlanetWeather.STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));

        at(5.0);

        assertThat(worlds.forced).containsOnly(Map.entry("test_one", WEATHER));
        assertThat(runner.now("test_one").orElseThrow().event().kind()).contains(PlanetWeather.STORM);
        assertThat(runner.events("test_one"))
                .extracting(SkyEvent::id)
                .containsExactly("multiversaltale:storm_test_one");
    }

    @Test
    void theSkyAPlaceIsMadeWithIsNobodysFixedWeather() {
        String own = sheet("test:one").weather();
        worlds.forced.put("test_one", own);
        worlds.configured.put("test_one", own);
        worlds.players.put("test_one", List.of(guest));
        asks(airy("test:one", 600, new PlanetWeather(PlanetWeather.STORM, 2, 60, 1, Optional.of(WEATHER))));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step < 500; step++) {
            at(5 + step * 0.02);
        }
        assertThat(messenger.textsTo(guest)).isNotEmpty();
        at(15.5);
        boolean covered = false;
        for (int step = 0; step < 1000; step++) {
            at(16 + step * 0.01);
            covered |= worlds.forced.get("test_one").equals(WEATHER);
        }
        assertThat(covered).isTrue();

        settings.offKinds.add(PlanetWeather.STORM);
        at(27.5);
        assertThat(worlds.forced).containsEntry("test_one", own);
    }

    @Test
    void aWeatherAnAdminFixedInAPlaceStays() {
        worlds.forced.put("test_one", "Admin_Rain");
        worlds.configured.put("test_one", "Admin_Rain");
        asks(airy("test:one", 600, daily(PlanetWeather.STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step < 100; step++) {
            at(5 + step * 0.01);
        }

        assertThat(worlds.forced).containsEntry("test_one", "Admin_Rain");
    }

    @Test
    void meteorsNeedNoAirAndComeUnderThePlacesOwnSky() {
        String own = sheet("test:one").weather();
        worlds.forced.put("test_one", own);
        worlds.configured.put("test_one", own);
        asks(airy("test:one", 0, new PlanetWeather(PlanetWeather.METEORS, 1, 2 * 1440, 1, Optional.empty())));
        worlds.open.add("test_one");
        clocks.times.put("test_one", SkyModel.time(2.5));

        boolean shown = false;
        for (int step = 0; step < 100; step++) {
            at(5 + step * 0.01);
            shown |= runner.shownKind("test_one").equals(Optional.of(PlanetWeather.METEORS));
        }
        assertThat(shown).isTrue();
        assertThat(worlds.forced).containsEntry("test_one", own);
    }

    @Test
    void aKindThatIsSwitchedOffShowsNothing() {
        asks(airy("test:one", 600, daily(PlanetWeather.STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));
        at(5.0);

        settings.offKinds.add(PlanetWeather.STORM);
        at(5.01);

        assertThat(worlds.forced).isEmpty();
        assertThat(runner.events("test_one")).isEmpty();
    }

    @Test
    void noWeatherWhereTheAirDoesNotFit() {
        asks(airy("test:one", 99, daily(PlanetWeather.STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));
        SkyEvent byFile = SkyEvent.builder("test:dust", "test:dust", SkyMoment.NEVER)
                .minutes(60)
                .places("test:one")
                .kind(PlanetWeather.STORM)
                .weather(WEATHER)
                .build();
        entries.events().add("test", 0, byFile);

        at(5.0);

        assertThat(worlds.forced).isEmpty();
        assertThat(runner.events("test_one")).isEmpty();
    }

    @Test
    void theWeatherOfAWorldCanBeReadAndItsChangesAreTold() {
        events.subscribe(
                WorldWeatherChanged.class,
                e -> said.add(e.world() + " " + e.after().weather().orElse("?") + " "
                        + e.after().event().orElse("?")));
        worlds.open.add(MAIN);
        night("test:a", WEATHER);
        assertThat(runner.weather(MAIN)).isEmpty();

        at(2.5);
        assertThat(runner.weather(MAIN)).contains(new WeatherNow(Optional.empty(), Optional.empty()));
        said.clear();

        at(2.51);
        assertThat(said).as("nothing changed").isEmpty();

        at(3.0);
        assertThat(runner.weather(MAIN)).contains(new WeatherNow(Optional.of(WEATHER), Optional.of("test:a")));
        at(3.001);
        assertThat(said).contains(MAIN + " " + WEATHER + " test:a");

        worlds.forced.put(MAIN, "Admins_Rain");
        at(3.01);
        assertThat(runner.weather(MAIN)).contains(new WeatherNow(Optional.of("Admins_Rain"), Optional.empty()));

        worlds.open.clear();
        at(3.02);
        assertThat(runner.weather(MAIN)).isEmpty();
    }

    private static PlaceSheet sheet(String id) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                id,
                "name",
                "terrain",
                "weather",
                unknown,
                unknown,
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                false,
                List.of());
    }

    @Test
    void aWeatherChangeIsToldByTheNextTurnAndNoneIsLost() {
        events.subscribe(
                WorldWeatherChanged.class, e -> said.add(e.after().weather().orElse("?")));
        worlds.open.add(MAIN);
        at(2.5);
        worlds.queued = true;
        at(2.51);
        at(2.52);
        worlds.forced.put(MAIN, "Admins_Rain");
        worlds.runOne();
        worlds.forced.put(MAIN, "MT_Other");
        worlds.runOne();
        assertThat(said).as("not on the world's thread").isEmpty();

        at(2.53);

        assertThat(said).containsExactly("Admins_Rain", "MT_Other");
    }

    @Test
    void theFirstLookAtAWorldTellsNothing() {
        events.subscribe(WorldWeatherChanged.class, e -> said.add("changed"));
        worlds.open.add(MAIN);
        worlds.forced.put(MAIN, "Admins_Rain");

        at(2.5);
        at(2.51);

        assertThat(said).isEmpty();
    }

    @Test
    void theWeatherOfNoWorldIsEmpty() {
        assertThat(runner.weather(null)).isEmpty();
    }

    @Test
    void oneBadSheetDoesNotTakeTheOtherEventsAway() {
        sheets.set(1, airy("test:two", 600, new PlanetWeather(PlanetWeather.STORM, 0.5, 0, 1, Optional.empty())));
        asks(airy("test:one", 600, daily(PlanetWeather.STORM)));
        night("test:a", WEATHER);

        at(3.0);

        assertThat(said).contains("+test:a");
        assertThat(runner.events("test_one")).extracting(SkyEvent::id).contains("multiversaltale:storm_test_one");
    }

    @Test
    void aPlaceWithoutASheetHasNoWeather() {
        SkyEvent dust = SkyEvent.builder("test:dust", "test:dust", SkyMoment.NEVER)
                .minutes(60)
                .kind(PlanetWeather.STORM)
                .weather(WEATHER)
                .build();
        entries.events().add("test", 0, dust);

        assertThat(runner.events(MAIN)).isEmpty();
    }

    @Test
    void airOfExactly100PascalIsEnoughAndAnUnknownPressureIsNot() {
        asks(airy("test:one", 100, daily(PlanetWeather.STORM)));

        assertThat(runner.events("test_one")).hasSize(1);
        assertThat(PlanetWeather.problem(PlanetWeather.STORM, new Fact.Unknown<>("?")))
                .isPresent();
    }

    @Test
    void anOccurrenceThatBeginsWhileOneRunsOnlyMakesItLonger() {
        worlds.players.put("test_one", List.of(guest));
        asks(airy("test:one", 600, daily(PlanetWeather.STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step <= 200; step++) {
            at(5.0 + step / 50.0);
        }

        assertThat(said).containsExactly("+multiversaltale:storm_test_one");
        assertThat(messenger.sent).isEmpty();

        assertThat(runner.stop(admin, "test_one").isSuccess()).isTrue();
        at(9.02);

        assertThat(said).containsExactly("+multiversaltale:storm_test_one", "-multiversaltale:storm_test_one STOPPED");
    }

    @Test
    void aStormDoesNotTouchTheWeatherAnAdminSet() {
        worlds.forced.put("test_one", "Admins_Rain");
        asks(airy("test:one", 600, daily(PlanetWeather.STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));

        at(5.0);
        at(5.01);

        assertThat(worlds.forced).containsOnly(Map.entry("test_one", "Admins_Rain"));
    }

    @Test
    void clockJumpsDoNotMakeAnAnyTimeEventSearchAgainAndAgain() {
        asks(airy("test:one", 600, new PlanetWeather(PlanetWeather.STORM, 1000, 0, 1, Optional.empty())));
        clocks.times.put("test_one", SkyModel.time(2.5));
        String storm = "multiversaltale:storm_test_one";

        for (double day : new double[] {500, 3, 40_000}) {
            at(day);
            int before = runner.searches;
            runner.next("test_one", storm);
            runner.next("test_one", storm);
            at(day + 0.001);
            runner.next("test_one", storm);
            assertThat(runner.searches - before).isLessThanOrEqualTo(1);
        }
    }

    @Test
    void queuedWorkThatStaysBrokenIsLoggedOnce() {
        night("test:a", WEATHER);
        messenger.broken = true;

        for (int i = 0; i < 2; i++) {
            at(2.7);
            at(2.77);
        }

        assertThat(log.lines)
                .filteredOn(line -> line.contains("could not be shown"))
                .hasSize(1);
    }

    @Test
    void aStormThatCanHurtIsAnnouncedToEveryoneAndSaysDanger() {
        worlds.players.put("test_one", List.of(guest));
        settings.weatherHurts = true;
        settings.skyNotices = false;
        settings.muted.add(guest);
        asks(airy("test:one", 600, new PlanetWeather(PlanetWeather.STORM, 1, 60, 1, Optional.of(WEATHER))));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step < 500; step++) {
            at(5 + step * 0.02);
        }

        assertThat(messenger.textsTo(guest)).isNotEmpty().allMatch(text -> text.contains("sky.soon_danger"));
    }

    @Test
    void aStormThatCannotHurtSaysNothingOfDanger() {
        worlds.players.put("test_one", List.of(guest));
        asks(airy("test:one", 600, new PlanetWeather(PlanetWeather.STORM, 1, 60, 1, Optional.of(WEATHER))));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step < 500; step++) {
            at(5 + step * 0.02);
        }

        assertThat(messenger.textsTo(guest)).isNotEmpty().noneMatch(text -> text.contains("danger"));
    }

    @Test
    void theKindShownIsOnlySaidWhileOurWeatherIsThere() {
        worlds.players.put("test_one", List.of(guest));
        asks(airy("test:one", 600, daily(PlanetWeather.STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));
        worlds.open.add("test_one");
        List<String> kinds = new ArrayList<>();
        for (int step = 0; step < 200; step++) {
            at(5 + step * 0.02);
            runner.shownKind("test_one").ifPresent(kinds::add);
        }
        assertThat(kinds).isNotEmpty().containsOnly(PlanetWeather.STORM);

        double day = 9;
        while (runner.shownKind("test_one").isEmpty()) {
            day += 0.005;
            at(day);
        }
        worlds.forced.put("test_one", "Admins_Rain");
        at(day + 0.001);
        assertThat(runner.shownKind("test_one")).isEmpty();
    }

    @Test
    void aWorldThatIsNullOrBlankHasNoSkyToTellOf() {
        for (String world : new String[] {null, "", "  "}) {
            assertThat(runner.season(world)).isEmpty();
            assertThat(runner.now(world)).isEmpty();
            assertThat(runner.weather(world)).isEmpty();
            assertThat(runner.next(world, "test:a")).isEmpty();
            assertThat(runner.moon(world)).isEmpty();
            assertThat(runner.nextPhase(world, MoonPhase.values()[0])).isEmpty();
        }
    }

    @Test
    void meteorsThatCanHurtAreAnnouncedAsDanger() {
        worlds.players.put("test_one", List.of(guest));
        settings.weatherHurts = true;
        settings.skyNotices = false;
        asks(airy("test:one", 0, new PlanetWeather(PlanetWeather.METEORS, 1, 60, 1, Optional.of(WEATHER))));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step < 500; step++) {
            at(5 + step * 0.02);
        }

        assertThat(messenger.textsTo(guest)).isNotEmpty().allMatch(text -> text.contains("sky.soon_danger"));
    }

    @Test
    void aTornadoThatCanHurtIsAnnouncedAsDanger() {
        worlds.players.put("test_one", List.of(guest));
        settings.weatherHurts = true;
        settings.skyNotices = false;
        asks(airy("test:one", 600, new PlanetWeather(PlanetWeather.TORNADO, 1, 60, 1, Optional.of(WEATHER))));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step < 500; step++) {
            at(5 + step * 0.02);
        }

        assertThat(messenger.textsTo(guest)).isNotEmpty().allMatch(text -> text.contains("sky.soon_danger"));
    }

    @Test
    void aDustStormOnlyShowsAndWarnsOfNoDangerEvenWhereWeatherMayHurt() {
        worlds.players.put("test_one", List.of(guest));
        settings.weatherHurts = true;
        settings.skyNotices = false;
        asks(airy("test:one", 600, daily(PlanetWeather.DUST_STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step < 500; step++) {
            at(5 + step * 0.02);
        }

        assertThat(messenger.textsTo(guest)).noneMatch(text -> text.contains("sky.soon_danger"));
        assertThat(PlanetWeather.hurts(PlanetWeather.DUST_STORM)).isFalse();
    }

    @Test
    void aDustStormShowsHytalesSandStormAndNeedsAir() {
        asks(airy("test:one", 600, new PlanetWeather(PlanetWeather.DUST_STORM, 1, 0, 1, Optional.empty())));
        clocks.times.put("test_one", SkyModel.time(2.5));

        at(5.0);

        assertThat(runner.now("test_one").orElseThrow().event().weather()).contains("Zone2_Sand_Storm");
        assertThat(PlanetWeather.problem(PlanetWeather.DUST_STORM, new Fact.Unknown<>("?")))
                .isPresent();
    }

    @Test
    void onMarsADustStormShowsOurOwnWeatherUnlessTheSheetNamesAnother() {
        var mars = airy("multiversaltale:mars", 636);
        var asked = new PlanetWeather(PlanetWeather.DUST_STORM, 10, 10, 1, Optional.empty());
        var named = new PlanetWeather(PlanetWeather.DUST_STORM, 10, 10, 1, Optional.of("Zone2_Sand_Storm"));

        assertThat(asked.event(mars).orElseThrow().weather()).contains("MT_Mars_Dust_Storm");
        assertThat(named.event(mars).orElseThrow().weather()).contains("Zone2_Sand_Storm");
    }

    @Test
    void meteorsComeBeforeAStormAtTheSameTime() {
        asks(airy("test:one", 600, daily(PlanetWeather.STORM), daily(PlanetWeather.METEORS)));
        clocks.times.put("test_one", SkyModel.time(2.5));

        at(5.0);

        assertThat(runner.now("test_one").orElseThrow().event().kind()).contains(PlanetWeather.METEORS);
    }

    @Test
    void tornadosComeBeforeMeteorsAtTheSameTime() {
        asks(airy("test:one", 600, daily(PlanetWeather.METEORS), daily(PlanetWeather.TORNADO)));
        clocks.times.put("test_one", SkyModel.time(2.5));

        at(5.0);

        assertThat(runner.now("test_one").orElseThrow().event().kind()).contains(PlanetWeather.TORNADO);
    }

    @Test
    void thePlacesOwnSkyForcedOverAnotherConfiguredWeatherIsSomebodys() {
        String own = sheet("test:one").weather();
        worlds.forced.put("test_one", own);
        worlds.configured.put("test_one", "Admins_Rain");
        asks(airy("test:one", 600, daily(PlanetWeather.STORM)));
        clocks.times.put("test_one", SkyModel.time(2.5));

        for (int step = 0; step < 100; step++) {
            at(5 + step * 0.01);
        }

        assertThat(worlds.forced).containsEntry("test_one", own);
    }

    @Test
    void noWorldShowsAsAnUnknownOne() {
        assertThat(runner.shownKind(null)).isEmpty();
    }

    @Test
    void theTurnIsCancelledByShutdownAndByASecondStart() {
        long running =
                scheduler.entries.stream().filter(entry -> !entry.cancelled).count();

        runner.start(context);
        assertThat(scheduler.entries.stream().filter(entry -> !entry.cancelled).count())
                .isEqualTo(running);

        runner.shutdown();
        assertThat(scheduler.entries.stream().filter(entry -> !entry.cancelled).count())
                .isEqualTo(running - 1);
    }

    private static net.ofatech.multiversaltale.domain.model.sky.WeatherKind.Builder hail() {
        return net.ofatech.multiversaltale.domain.model.sky.WeatherKind.builder(
                        "mymod:hail", "Hail", (world, spot) -> {})
                .weather(WEATHER);
    }

    @Test
    void aSheetCanAskForAKindAModAddedAndItsEventEndsWhenTheKindGoes() {
        Subscription added = api.addWeatherKind("mymod", 0, hail().build());
        asks(airy("test:one", 600, daily("mymod:hail")));
        runner.stop(admin, MAIN);
        clocks.times.put("test_one", SkyModel.time(2.5));
        at(2.5);
        assertThat(runner.start(admin, "test_one", "mymod:hail_test_one").isSuccess())
                .isTrue();
        at(2.51);
        assertThat(said).contains("+mymod:hail_test_one by hand");

        said.clear();
        at(2.52);
        assertThat(said).noneMatch(line -> line.startsWith("-mymod:hail_test_one"));

        added.close();
        at(2.53);
        assertThat(said).anyMatch(line -> line.startsWith("-mymod:hail_test_one"));

        assertThat(runner.start(admin, "test_one", "mymod:hail_test_one").isSuccess())
                .isFalse();
    }

    @Test
    void aSheetThatAsksForAKindNobodyAddedKeepsWorkingAndIsLoggedOnce() {
        asks(airy("test:one", 600, daily("mymod:nothing"), daily(PlanetWeather.STORM)));
        entries.allModsStarted();

        at(2.5);
        at(2.51);

        assertThat(log.lines).filteredOn(line -> line.contains("mymod:nothing")).hasSize(1);
    }

    @Test
    void aKindWithItsOwnSwitchGetsItFromTheSettings() {
        entries.kinds().add("mymod", 0, hail().build());

        assertThat(settings.offeredKinds).containsExactly("mymod mymod:hail");
    }

    @Test
    void anAddedKindThatCanHurtIsDangerousOnlyWhileItsSwitchesAreOn() {
        entries.kinds().add("mymod", 0, hail().hurtsPlayers().breaksBlocks().build());
        assertThat(entries.kinds().dangerous("mymod:hail", settings)).isFalse();
        settings.weatherHurts = true;
        assertThat(entries.kinds().dangerous("mymod:hail", settings)).isFalse();
        settings.weatherBreaksBlocks = true;
        assertThat(entries.kinds().dangerous("mymod:hail", settings)).isTrue();
        settings.offKinds.add("mymod:hail");
        assertThat(entries.kinds().dangerous("mymod:hail", settings)).isFalse();
    }

    @Test
    void aKindThatNeedsAirDoesNotComeToAPlaceWithoutIt() {
        entries.kinds().add("mymod", 0, hail().needsAir().build());
        asks(airy("test:one", 0));
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:dust", "test:dust", SkyMoment.NEVER)
                                .minutes(600)
                                .places("test:one")
                                .kind("mymod:hail")
                                .weather(WEATHER)
                                .build());
        runner.stop(admin, MAIN);
        clocks.times.put("test_one", SkyModel.time(2.5));
        at(2.5);

        assertThat(runner.start(admin, "test_one", "test:dust").isSuccess()).isFalse();
    }

    @Test
    void noLockOfOursIsHeldWhileAnotherModsStrikeRuns() {
        SkyApi sky = new SkyService(entries, runner);
        net.ofatech.multiversaltale.domain.model.sky.WeatherKind other =
                net.ofatech.multiversaltale.domain.model.sky.WeatherKind.builder(
                                "other:rain", "Rain", (world, spot) -> {})
                        .build();
        List<Boolean> cameBack = new ArrayList<>();
        sky.addWeatherKind(
                "mymod",
                0,
                net.ofatech.multiversaltale.domain.model.sky.WeatherKind.builder(
                                "mymod:hail", "Hail", (world, spot) -> {
                                    Thread api = new Thread(() -> {
                                        sky.weather(MAIN);
                                        sky.addWeatherKind("other", 0, other).close();
                                    });
                                    api.setDaemon(true);
                                    api.start();
                                    try {
                                        api.join(5_000);
                                    } catch (InterruptedException e) {
                                        Thread.currentThread().interrupt();
                                    }
                                    cameBack.add(!api.isAlive());
                                })
                        .build());
        List<Consumer<LivingBody>> turns = new ArrayList<>();
        Craters craters = new Craters(world -> false, worlds, block -> Optional.empty(), now -> false, clock, () -> 0);
        StormModule storms = new StormModule(
                world -> Optional.of("mymod:hail"),
                places,
                (player, head) -> false,
                messenger,
                (player, key) -> key,
                clock,
                turns::add,
                craters,
                () -> 0,
                entries.kinds(),
                worlds,
                events::publish,
                world -> 0,
                modId -> true);
        storms.start(context);

        FakeBody body = new FakeBody(new Spot(MAIN, 0, 70, 0));
        turns.forEach(turn -> turn.accept(body));

        assertThat(cameBack).containsExactly(true);
    }

    @Test
    void aKindThatCameAndWentAndIsStillAskedForIsSaidAgain() {
        asks(airy("test:one", 600, daily("mymod:hail")));
        entries.allModsStarted();
        at(2.5);
        Subscription added = entries.kinds().add("mymod", 0, hail().build());
        at(2.51);
        added.close();

        at(2.52);
        at(2.53);

        assertThat(log.lines)
                .filteredOn(line -> line.contains("No mod added the weather kind mymod:hail"))
                .hasSize(2);
    }

    @ParameterizedTest
    @CsvSource({",", "Admins_Rain,Admins_Rain"})
    void aWeatherChangeThatNeverRanIsTriedAgainWithoutOverwritingAnybody(String meanwhile, String kept) {
        night("test:a", WEATHER);
        worlds.open.add(MAIN);
        worlds.queued = true;
        at(3.0);
        worlds.drop();
        if (meanwhile != null) {
            worlds.forced.put(MAIN, meanwhile);
        }
        at(3.001);
        worlds.run();
        assertThat(worlds.forced.get(MAIN)).isEqualTo(kept == null ? WEATHER : kept);

        at(3.3);
        worlds.drop();
        at(3.301);
        worlds.run();
        assertThat(worlds.forced.get(MAIN)).isEqualTo(kept);
    }

    @ParameterizedTest
    @CsvSource({"3.0, 3.001", "3.3, 3.301"})
    void aWeatherChangeThatThrewIsTriedAgain(double when, double later) {
        night("test:a", WEATHER);
        worlds.open.add(MAIN);
        if (when > 3.0) {
            at(3.0);
        }
        worlds.onForce = () -> {
            throw new IllegalStateException("not now");
        };
        at(when);

        at(later);

        assertThat(worlds.forced.get(MAIN)).isEqualTo(when > 3.0 ? null : WEATHER);
    }

    @Test
    void aWeatherThatCannotBeSetIsNotTriedForEver() {
        night("test:a", WEATHER);
        worlds.open.add(MAIN);
        Runnable[] fail = new Runnable[1];
        fail[0] = () -> {
            worlds.onForce = fail[0];
            throw new IllegalStateException("never");
        };
        worlds.onForce = fail[0];

        for (int i = 0; i < 20; i++) {
            at(3.0 + i * 0.001);
        }

        assertThat(worlds.forces).isEqualTo(5);
        assertThat(log.lines)
                .filteredOn(line -> line.contains("could not be changed"))
                .hasSize(1);
    }

    @Test
    void aChangeThatWaitsForAWorldThatClosedIsForgotten() {
        night("test:a", WEATHER);
        worlds.open.add(MAIN);
        worlds.queued = true;
        at(3.0);
        worlds.drop();
        worlds.open.remove(MAIN);
        at(3.001);

        worlds.open.add(MAIN);
        worlds.queued = false;
        at(3.002);

        assertThat(worlds.forced).doesNotContainKey(MAIN);
    }

    @Test
    void badInputThroughTheApiIsRefusedByName() {
        SkyService sky = new SkyService(entries, runner);
        var kind = hail().build();

        assertThatThrownBy(() -> sky.addWeatherKind(null, 0, kind)).hasMessageContaining("modId");
        assertThatThrownBy(() -> sky.addWeatherKind("mymod", 0, null)).hasMessageContaining("kind");
        assertThatThrownBy(() -> sky.addWeatherKind("other", 0, kind)).hasMessageContaining("mymod:hail");
    }

    @Test
    void aSkyThatBeginsAgainIsAnotherShowing() {
        night("test:a", WEATHER);
        worlds.open.add(MAIN);
        at(3.0);
        long first = runner.shownSince(MAIN);
        at(3.001);
        assertThat(runner.shownSince(MAIN)).isEqualTo(first);

        at(3.3);
        at(4.0);

        assertThat(worlds.forced).containsEntry(MAIN, WEATHER);
        assertThat(runner.shownSince(MAIN)).isNotZero().isNotEqualTo(first);
    }

    @Test
    void anEventStartedByHandIsGoneAfterARestart() {
        entries.events().add("test", 0, handOnly("test:a"));
        at(2.4);
        assertThat(runner.start(admin, MAIN, "test:a").isSuccess()).isTrue();
        at(2.41);

        runner.shutdown();
        said.clear();
        runner.start(context);
        at(2.42);

        assertThat(said).isEmpty();
        assertThat(runner.stop(admin, MAIN).isFailure()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "multiversaltale:weather-storm",
        "multiversaltale:weather-aurora",
        "multiversaltale:weather-meteors",
        "multiversaltale:weather-tornado",
        "multiversaltale:weather-dust-storm",
    })
    void aPlaceWeatherKindHappensOnlyWhileItsSwitchIsOn(String setting) {
        realStart();
        String kindId = "multiversaltale:"
                + setting.substring("multiversaltale:weather-".length()).replace('-', '_');
        asks(airy("test:one", 600, daily(kindId)));
        clocks.times.put("test_one", SkyModel.time(2.5));
        worlds.open.add("test_one");

        real.stored.put(setting, false);
        realAt(5.0);
        assertThat(worlds.forced).doesNotContainKey("test_one");

        real.stored.put(setting, true);
        realAt(5.01);
        assertThat(worlds.forced).containsEntry("test_one", WEATHER);
    }

    @Test
    void skyEventsRunOnlyWhileSkyEventsAreOn() {
        realStart();
        night("test:a", WEATHER);
        clocks.times.put(MAIN, SkyModel.time(2.5));
        worlds.open.add(MAIN);

        real.stored.put("multiversaltale:sky-events", false);
        realAt(3.0);
        assertThat(said).doesNotContain("+test:a");
        assertThat(worlds.forced).doesNotContainKey(MAIN);

        real.stored.put("multiversaltale:sky-events", true);
        realAt(3.01);
        assertThat(said).contains("+test:a");
        assertThat(worlds.forced).containsEntry(MAIN, WEATHER);
    }

    @Test
    void skyNoticesTellOnlyWhileNoticesAreOn() {
        realStart();
        real.stored.put("multiversaltale:sky-notices", false);
        night("test:quiet", WEATHER);
        clocks.times.put(MAIN, SkyModel.time(2.5));
        worlds.open.add(MAIN);
        List<String> before = new ArrayList<>(messenger.textsTo(admin));
        realAt(2.7);
        realAt(2.755);
        realAt(2.762);
        assertThat(messenger.textsTo(admin)).isEqualTo(before);

        real.stored.put("multiversaltale:sky-notices", true);
        night("test:a", WEATHER);
        realAt(2.7);
        realAt(2.755);
        realAt(2.762);
        assertThat(messenger.textsTo(admin))
                .filteredOn(text -> text.contains("test:a"))
                .containsExactly("multiversaltale.sky.soon test:a");
    }

    @Test
    void mySkyNoticesTellOnlyThePlayersWhoOptedIn() {
        worlds.players.put(MAIN, List.of(admin, guest));
        realStart();
        String guestOut =
                "multiversaltale:my-sky-notices@" + net.ofatech.controlcore.domain.model.PlayerId.of(guest.value());
        real.stored.put("multiversaltale:sky-notices", true);
        real.stored.put(guestOut, false);

        // Guest opted out, admin opted in (default): only the admin is told.
        Subscription first = night("test:a", WEATHER);
        clocks.times.put(MAIN, SkyModel.time(2.5));
        worlds.open.add(MAIN);
        realAt(2.7);
        realAt(2.762);
        assertThat(messenger.textsTo(admin)).contains("multiversaltale.sky.soon test:a");
        assertThat(messenger.textsTo(guest)).noneMatch(text -> text.contains("test:a"));
        int toldAdmin = messenger.textsTo(admin).size();
        int toldGuest = messenger.textsTo(guest).size();

        // Guest opted in: both are told of the new event. First one closes, so it cannot announce again.
        first.close();
        real.stored.put(guestOut, true);
        night("test:b", WEATHER);
        clocks.times.put(MAIN, SkyModel.time(5.5));
        realAt(5.762);
        assertThat(messenger.textsTo(admin)).hasSizeGreaterThan(toldAdmin);
        assertThat(messenger.textsTo(admin)).contains("multiversaltale.sky.soon test:b");
        assertThat(messenger.textsTo(guest)).hasSizeGreaterThan(toldGuest);
        assertThat(messenger.textsTo(guest)).contains("multiversaltale.sky.soon test:b");
    }

    @Test
    void realismDecidesWhetherTheMoonIsDrawn() {
        realStart();
        clocks.main = SkyModel.time(1.0);

        real.stored.put("multiversaltale:realism", "balanced");
        assertThat(realRunner.moon(MAIN)).isPresent();

        real.stored.put("multiversaltale:realism", "off");
        assertThat(realRunner.moon(MAIN)).isEmpty();
    }

    @Test
    void anAddonWeatherKindHappensOnlyWhileItsSwitchIsOn() {
        realStart();
        entries.kinds().add("mymod", 0, hail().build());
        asks(airy("test:one", 600, daily("mymod:hail")));
        clocks.times.put("test_one", SkyModel.time(2.5));
        worlds.open.add("test_one");

        real.stored.put("multiversaltale:weather-mymod.hail", false);
        realAt(5.0);
        assertThat(worlds.forced).doesNotContainKey("test_one");

        real.stored.put("multiversaltale:weather-mymod.hail", true);
        realAt(5.01);
        assertThat(worlds.forced).containsEntry("test_one", WEATHER);
    }

    @Test
    void anAddonEventStartsOnlyWhileItsSwitchIsOn() {
        realStart();
        SkyEvent mine = SkyEvent.builder("mymod:x", "x", SkyMoment.NIGHT)
                .minutes(60)
                .weather(WEATHER)
                .places("test:one")
                .build();
        entries.events().add("mymod", 0, mine);
        clocks.times.put("test_one", SkyModel.time(2.5));
        worlds.open.add("test_one");

        clocks.main = SkyModel.time(2.5);
        real.stored.put("multiversaltale:event-mymod.x", true);
        assertThat(realRunner.next("test_one", "mymod:x")).isPresent();

        real.stored.put("multiversaltale:event-mymod.x", false);
        assertThat(realRunner.next("test_one", "mymod:x")).isEmpty();
    }

    @Test
    void seasonsDecideWhetherTheYearHasASeason() {
        realStart();
        clocks.main = SkyModel.time(2.5);

        real.stored.put("multiversaltale:seasons", true);
        assertThat(realRunner.season(MAIN)).isPresent();

        real.stored.put("multiversaltale:seasons", false);
        assertThat(realRunner.season(MAIN)).isEmpty();
    }

    @Test
    void seasonCropsChangeHowFastCropsGrow() {
        realStart();
        clocks.main = SkyModel.time(3);

        real.stored.put("multiversaltale:seasons", true);
        real.stored.put("multiversaltale:year-days", 8);
        real.stored.put("multiversaltale:season-crops", true);
        realAt(3);
        double with = realRunner.growth(MAIN, 2);

        real.stored.put("multiversaltale:season-crops", false);
        realAt(3);
        double without = realRunner.growth(MAIN, 2);

        assertThat(with).isNotEqualTo(without);
        assertThat(without).isEqualTo(1);
    }

    @Test
    void yearDaysChangeTheYearsLength() {
        realStart();
        clocks.main = SkyModel.time(10);

        real.stored.put("multiversaltale:year-days", 8);
        int shortDay = realRunner.season(MAIN).orElseThrow().dayOfYear();

        real.stored.put("multiversaltale:year-days", 0);
        int realDay = realRunner.season(MAIN).orElseThrow().dayOfYear();

        assertThat(shortDay).isNotEqualTo(realDay);
    }

    @Test
    void ownMoonPicturesChangeTheDrawnMoonPhase() {
        realStart();
        clocks.main = SkyModel.time(2.5);

        real.stored.put("multiversaltale:own-moon-pictures", true);
        realAt(2.5);
        MoonPhase with = realRunner.moon(MAIN).orElseThrow().phase();

        real.stored.put("multiversaltale:own-moon-pictures", false);
        realAt(2.5);
        MoonPhase without = realRunner.moon(MAIN).orElseThrow().phase();

        assertThat(with).isNotEqualTo(without);
    }

    @Test
    void moreEclipsesMakeTheNextEclipseComeSooner() {
        realStart();
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:eclipse", "e", SkyMoment.SOLAR_ECLIPSE)
                                .build());
        clocks.main = SkyModel.time(1);

        real.stored.put("multiversaltale:own-moon-pictures", true);
        real.stored.put("multiversaltale:moon-eclipses", "more");
        realAt(1);
        Optional<java.time.LocalDateTime> moreNext = realRunner.next(MAIN, "test:eclipse");

        real.stored.put("multiversaltale:moon-eclipses", "real");
        realAt(1);
        Optional<java.time.LocalDateTime> realNext = realRunner.next(MAIN, "test:eclipse");

        assertThat(moreNext).isPresent();
        assertThat(realNext).isPresent();
        assertThat(moreNext.get()).isBefore(realNext.get());
    }
}
