package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.PlaceWorlds;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;
import net.ofatech.multiversaltale.domain.ports.game.PlayerTime;
import net.ofatech.multiversaltale.domain.ports.place.TimeKeeper;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerTime;
import net.ofatech.multiversaltale.fakes.FakePlayers;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.FakeWorldJumps;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ClockModuleTest {

    private static final Fact<Double> UNKNOWN = new Fact.Unknown<>("?");
    private static final String MOON = "test_moon";
    private static final String MARS = "test_mars";
    private static final String FOG = "test_fog";
    private static final String CLOUD = "test_cloud";

    /** The first full moon. */
    private static final LocalDateTime FULL = LocalDateTime.of(1, 1, 2, 0, 0);

    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakeWorldJumps jumps = new FakeWorldJumps();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final RecordingLog log = new RecordingLog();
    private final Set<String> ours =
            new HashSet<>(Set.of(MOON, MARS, FOG, CLOUD, "test_ground_day", "test_ground_night"));
    private boolean moonFacesUs = true;
    private String moonAround = SkyEvent.MAIN_WORLD;
    private ClockModule module;
    private PlaceWorlds worlds;
    private Places places;

    @Test
    void aBalancedMoonDayIsTheMonthOfFiveDays() {
        open(MOON);
        start();

        assertThat(clocks.days.get(MOON)).hasValue(5 * 2880);
    }

    @Test
    void aRealMoonDayIsTheRealMonth() {
        settings.realism = Realism.REAL;
        open(MOON);
        start();

        assertThat(clocks.days.get(MOON).orElseThrow()).isCloseTo(29.53 * 2880, within(0.01));
    }

    @Test
    void otherPlacesGetTheLengthFromTheirSheet() {
        open(MARS);
        start();
        assertThat(clocks.days.get(MARS)).hasValue(2 * 2880);

        settings.realism = Realism.REAL;
        scheduler.runAll();
        assertThat(clocks.days.get(MARS)).hasValue(4 * 2880);
    }

    @Test
    void aMonthIsCountedInDaysOfTheMainWorld() {
        clocks.mainDaySeconds = 100;
        open(MOON);
        start();

        assertThat(clocks.days.get(MOON)).hasValue(500);
    }

    @Test
    void offAndUnknownKeepHytalesDay() {
        open(FOG);
        start();
        assertThat(clocks.days.get(FOG)).isEqualTo(OptionalDouble.empty());

        settings.realism = Realism.OFF;
        open(MOON);
        LocalDateTime before = clocks.times.get(MOON);
        scheduler.runAll();
        assertThat(clocks.days.get(MOON)).isEqualTo(OptionalDouble.empty());
        assertThat(clocks.times.get(MOON)).isEqualTo(before);
    }

    @Test
    void aPlaceWithAWeakerPullGetsAFasterJumpAndTheMainWorldIsNeverTouched() {
        open(MOON);
        open(MARS);
        start();

        assertThat(jumps.scales.get(MOON)).isCloseTo(Math.sqrt(9.80665 / 1.62), within(1e-9));
        assertThat(jumps.scales.get(MARS)).isEqualTo(1);
        assertThat(jumps.scales).containsOnlyKeys(MOON, MARS);

        settings.realism = Realism.OFF;
        scheduler.runAll();
        assertThat(jumps.scales.get(MOON)).isEqualTo(1);
    }

    @Test
    void anAdminsLowerHighestJumpHoldsOnArrivalAndAfterAChange() {
        settings.jumpCap = 5;
        start();
        worlds.open(places.all().stream()
                .filter(place -> place.worldName().equals(MOON))
                .findFirst()
                .orElseThrow());

        // 3.03 times the normal jump speed is 20 blocks, and height grows with the speed squared.
        assertThat(jumps.scales.get(MOON)).isCloseTo(3.03 * Math.sqrt(5 / 20.0), within(1e-9));

        settings.jumpCap = 20;
        open(MOON);
        scheduler.runAll();
        assertThat(jumps.scales.get(MOON)).isCloseTo(Math.sqrt(9.80665 / 1.62), within(1e-9));
    }

    @Test
    void aPlaceOpenedForTheFirstTimeHasItsJumpBeforeAnybodyArrives() {
        start();
        assertThat(jumps.scales).isEmpty();

        worlds.open(places.all().stream()
                .filter(place -> place.worldName().equals(MOON))
                .findFirst()
                .orElseThrow());

        assertThat(jumps.scales).containsOnlyKeys(MOON);
    }

    @Test
    void afterTheStopAnOpenedWorldIsLeftAlone() {
        start();
        module.shutdown();
        assertThat(jumps.released).isTrue();

        worlds.open(places.all().stream()
                .filter(place -> place.worldName().equals(MOON))
                .findFirst()
                .orElseThrow());

        assertThat(jumps.scales).isEmpty();
    }

    @Test
    void aWorldThatIsNotOursKeepsItsJump() {
        ours.remove(MOON);
        open(MOON);
        start();

        assertThat(jumps.scales).isEmpty();
    }

    @Test
    void itIsNoonOnTheMoonWhenItIsFull() {
        open(MOON);
        start();

        assertThat(clocks.times.get(MOON).toLocalTime()).isEqualTo("12:00");
    }

    @Test
    void onTheWorldsFirstDayTheMoonsClockIsNeverSetBack() {
        open(MOON);
        clocks.main = LocalDateTime.of(1, 1, 1, 0, 0);
        start();

        for (int turn = 1; turn <= 5; turn++) {
            // A real minute: half an hour in the main world, six minutes on the Moon.
            clocks.main = clocks.main.plusMinutes(30);
            LocalDateTime running = clocks.times.get(MOON).plusMinutes(6);
            clocks.times.put(MOON, running);
            scheduler.runAll();
            assertThat(clocks.times.get(MOON)).as("turn %d", turn).isAfterOrEqualTo(running);
        }
    }

    @Test
    void aMoonOpenedForTheFirstTimeHasItsDayAndTimeBeforeTheNextTurn() {
        start();
        open(MOON);

        openMoon();

        assertThat(clocks.days.get(MOON)).hasValue(5 * 2880);
        assertThat(clocks.times.get(MOON).toLocalTime()).isEqualTo("12:00");
    }

    @Test
    void aClockThatIsAlmostRightIsLeftAlone() {
        open(MOON);
        start();
        clocks.corrected.clear();

        clocks.times.computeIfPresent(MOON, (world, time) -> time.plusSeconds(20));
        scheduler.runAll();
        assertThat(clocks.corrected).isEmpty();

        clocks.times.computeIfPresent(MOON, (world, time) -> time.minusSeconds(80));
        scheduler.runAll();
        assertThat(clocks.corrected).containsExactly(MOON);
    }

    @Test
    void settingTheTimeOnTheMoonIsUndoneAndLoggedOnce() {
        open(MOON);
        start();
        assertThat(log.lines).as("the first time is not worth a line").isEmpty();

        for (int i = 0; i < 3; i++) {
            clocks.times.put(MOON, FULL.plusHours(3));
            scheduler.runAll();
        }

        assertThat(clocks.times.get(MOON).toLocalTime()).isEqualTo("12:00");
        assertThat(log.lines).hasSize(1).first().asString().contains(MOON);
    }

    @Test
    void theMoonFollowsTheMainWorldBothWays() {
        open(MOON);
        start();

        clocks.main = FULL.plusHours(60);
        scheduler.runAll();
        assertThat(clocks.times.get(MOON).toLocalTime()).isEqualTo("00:00");

        clocks.main = FULL;
        scheduler.runAll();
        assertThat(clocks.times.get(MOON).toLocalTime()).isEqualTo("12:00");
    }

    @Test
    void theMoonsTimeStopsAndGoesOnWithTheMainWorlds() {
        open(MOON);
        open(MARS);
        start();
        assertThat(clocks.stopped).containsEntry(MOON, false);

        clocks.mainSpeed = OptionalDouble.of(0);
        scheduler.runAll();
        assertThat(clocks.stopped).containsEntry(MOON, true);
        assertThat(clocks.days.get(MOON)).hasValue(5 * 2880);

        clocks.mainSpeed = OptionalDouble.empty();
        scheduler.runAll();
        assertThat(clocks.stopped).containsEntry(MOON, false).doesNotContainKey(MARS);
    }

    @Test
    void aStoppedMoonIsStillPutRightWhenTheMainWorldsTimeIsSet() {
        open(MOON);
        clocks.mainSpeed = OptionalDouble.of(0);
        start();
        clocks.corrected.clear();

        scheduler.runAll();
        assertThat(clocks.corrected).isEmpty();

        clocks.main = FULL.plusHours(60);
        scheduler.runAll();
        assertThat(clocks.times.get(MOON).toLocalTime()).isEqualTo("00:00");
        assertThat(clocks.stopped).containsEntry(MOON, true);
    }

    @Test
    void theMoonRunsAsFastAsTheMainWorldDoesNow() {
        open(MOON);
        open(MARS);
        clocks.mainSpeed = OptionalDouble.of(60);
        start();

        assertThat(clocks.days.get(MOON)).hasValue(5 * 1440);
        assertThat(clocks.days.get(MARS))
                .as("other places have a day of their own")
                .hasValue(2 * 2880);
    }

    @Test
    void aMoonThatNoLongerFollowsGoesOnOnlyIfWeStoppedIt() {
        open(MOON);
        settings.realism = Realism.OFF;
        start();
        assertThat(clocks.stopped).isEmpty();

        settings.realism = Realism.BALANCED;
        clocks.mainSpeed = OptionalDouble.of(0);
        scheduler.runAll();
        assertThat(clocks.stopped).containsEntry(MOON, true);

        settings.realism = Realism.OFF;
        scheduler.runAll();
        assertThat(clocks.stopped).containsEntry(MOON, false);

        clocks.stopped.clear();
        scheduler.runAll();
        assertThat(clocks.stopped).isEmpty();
    }

    @Test
    void aStoppedMoonGoesOnWhenItsSheetNoLongerFacesUs() {
        open(MOON);
        clocks.mainSpeed = OptionalDouble.of(0);
        start();
        assertThat(clocks.stopped).containsEntry(MOON, true);

        moonFacesUs = false;
        places.reload();
        scheduler.runAll();
        assertThat(clocks.stopped).containsEntry(MOON, false);
    }

    @Test
    void aStopThatIsOverIsForgotten() {
        open(MOON);
        clocks.mainSpeed = OptionalDouble.of(0);
        start();
        clocks.mainSpeed = OptionalDouble.empty();
        scheduler.runAll();
        clocks.stopped.clear();

        settings.realism = Realism.OFF;
        scheduler.runAll();
        assertThat(clocks.stopped).as("a stop by an admin is not ours to end").isEmpty();
    }

    @Test
    void aMoonThatTurnsOrCirclesSomethingElseKeepsItsOwnClock() {
        moonFacesUs = false;
        open(MOON);
        start();
        assertThat(clocks.corrected).isEmpty();
        assertThat(clocks.days.get(MOON).orElseThrow()).isCloseTo(Math.sqrt(29.53) * 2880, within(0.01));

        moonFacesUs = true;
        moonAround = "test:mars";
        module = null;
        start();
        assertThat(clocks.corrected).isEmpty();
    }

    @Test
    void closedWorldsAndWorldsOfOthersAreNotTouched() {
        open(MARS);
        ours.remove(MARS);
        start();

        assertThat(clocks.days).isEmpty();
        assertThat(clocks.corrected).isEmpty();
    }

    @Test
    void withoutAMainWorldOnlyTheDaysAreSet() {
        open(MOON);
        clocks.main = null;
        start();

        assertThat(clocks.days).containsKey(MOON);
        assertThat(clocks.corrected).isEmpty();
    }

    @Test
    void itLooksOnceAMinuteAndAtOnceWhenTheSettingChanges() {
        open(MARS);
        start();
        assertThat(scheduler.entries).hasSize(1);
        assertThat(scheduler.entries.getFirst().period).isEqualTo(Duration.ofMinutes(1));

        settings.realism = Realism.REAL;
        List.copyOf(settings.realismListeners).forEach(Runnable::run);
        assertThat(clocks.days.get(MARS)).hasValue(4 * 2880);

        module.shutdown();
        assertThat(settings.realismListeners).isEmpty();
    }

    @Test
    void oneBrokenWorldDoesNotStopTheOthers() {
        open(MOON);
        open(MARS);
        open(FOG);
        clocks.broken = MARS;
        start();

        assertThat(clocks.days).containsOnlyKeys(MOON, FOG);
    }

    private void open(String world) {
        clocks.main = FULL;
        clocks.times.put(world, LocalDateTime.of(1, 1, 1, 5, 30));
    }

    private final Set<String> keptTimes = new HashSet<>();
    private final FakePlayerTime playerTime = new FakePlayerTime();
    private final FakePlayers players = new FakePlayers();
    private final TimeKeeper keeper = world -> {
        keptTimes.add(world);
        return () -> keptTimes.remove(world);
    };
    private boolean floating;
    private Capabilities capabilities;

    @Test
    void openSpaceAtNoonRestartsThePausedClockOnce() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 12, 0));
        clocks.stopped.put(FOG, true);
        settings.realism = Realism.OFF;

        start();

        assertThat(clocks.times.get(FOG)).isEqualTo(LocalDateTime.of(2001, 3, 4, 12, 0));
        assertThat(clocks.stopped).containsEntry(FOG, false);
        assertThat(clocks.days.get(FOG)).isEqualTo(OptionalDouble.empty());
        assertThat(keptTimes).doesNotContain(FOG);

        module.shutdown();
        assertThat(keptTimes).isEmpty();
    }

    @Test
    void openSpaceNotAtNoonStaysPaused() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        clocks.stopped.put(FOG, true);
        settings.realism = Realism.OFF;

        start();

        assertThat(clocks.times.get(FOG)).isEqualTo(LocalDateTime.of(2001, 3, 4, 3, 30));
        assertThat(clocks.stopped).containsEntry(FOG, true);
        assertThat(clocks.days.get(FOG)).isEqualTo(OptionalDouble.empty());
    }

    @Test
    void openSpaceAdminPauseStaysPausedAcrossTurnsAndRestart() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 12, 0));
        clocks.stopped.put(FOG, true);
        settings.realism = Realism.OFF;

        start();

        // Restarted once at noon
        assertThat(clocks.stopped).containsEntry(FOG, false);

        // An admin pauses it again at noon
        clocks.stopped.put(FOG, true);
        scheduler.runAll();
        scheduler.runAll();
        assertThat(clocks.stopped).containsEntry(FOG, true);

        // A module restart does not restart an admin's pause
        module.shutdown();
        module.start(new ModuleContext(capabilities, null, bus, scheduler, log));
        scheduler.runAll();
        assertThat(clocks.stopped).containsEntry(FOG, true);
    }

    /** Only a world whose clock we set is ours to hold; a changed day length leaves /time working. */
    @Test
    void theMoonsTimeIsOursWhileItFollowsTheMonth() {
        open(MOON);
        open(MARS);
        start();
        assertThat(keptTimes).containsExactly(MOON);

        settings.realism = Realism.OFF;
        scheduler.runAll();
        assertThat(keptTimes).isEmpty();
    }

    private final List<Consumer<LivingBody>> everySecond = new ArrayList<>();

    @Test
    void eachPlayerIsAskedToJumpAsTheirWorldDoes() {
        Map<PlayerId, Double> asked = new HashMap<>();
        movement = new PlayerMovement() {
            @Override
            public boolean frozen(PlayerId player) {
                return false;
            }

            @Override
            public void jump(PlayerId player, double factor) {
                asked.put(player, factor);
            }
        };
        open(MOON);
        start();
        FakeBody body = new FakeBody(new Spot(MOON, 0, 0, 0));

        runEverySecond(body);
        assertThat(asked.get(body.player())).isCloseTo(Math.sqrt(9.80665 / 1.62), within(1e-9));

        body.head = new Spot("elsewhere", 0, 0, 0);
        runEverySecond(body);
        assertThat(asked.get(body.player())).isEqualTo(1);
    }

    private PlayerMovement movement = new PlayerMovement() {
        @Override
        public boolean frozen(PlayerId player) {
            return false;
        }

        @Override
        public void jump(PlayerId player, double factor) {}
    };

    private void start() {
        places = Places.withoutOwners(() -> new PlaceCatalog(
                List.of(
                        place("test:moon", known(29.53), false),
                        place("test:mars", known(4), false),
                        place("test:ground_day", UNKNOWN, false, Optional.of(FixedSky.DAY)),
                        place("test:ground_night", UNKNOWN, false, Optional.of(FixedSky.NIGHT)),
                        place("test:fog", UNKNOWN, true),
                        place("test:cloud", UNKNOWN, true),
                        place("test:other", UNKNOWN, true)),
                List.of(new SkyBody(
                        "test:moon",
                        "name",
                        UNKNOWN,
                        UNKNOWN,
                        Optional.of(new Orbit(moonAround, UNKNOWN, UNKNOWN, UNKNOWN, moonFacesUs)),
                        Optional.empty())),
                List.of()));
        capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                Object found = capability == PlaceSettings.class
                        ? settings
                        : capability == TimeKeeper.class
                                ? keeper
                                : capability == PlayerMovement.class
                                        ? movement
                                        : capability == PlayerTime.class ? playerTime : null;
                return Optional.ofNullable(found).map(capability::cast);
            }
        };
        module = new ClockModule(
                places,
                ours::contains,
                clocks,
                jumps,
                everySecond::add,
                worlds = new PlaceWorlds(
                        places, place -> CompletableFuture.completedFuture(null), log, () -> Instant.EPOCH),
                playerTime);
        module.start(new ModuleContext(capabilities, null, bus, scheduler, log));
        scheduler.runAll();
    }

    private void startWith(PlaceSettings settings) {
        places = Places.withoutOwners(() -> new PlaceCatalog(
                List.of(
                        place("test:moon", known(29.53), false),
                        place("test:mars", known(4), false),
                        place("test:ground_day", UNKNOWN, false, Optional.of(FixedSky.DAY)),
                        place("test:ground_night", UNKNOWN, false, Optional.of(FixedSky.NIGHT)),
                        place("test:fog", UNKNOWN, true),
                        place("test:cloud", UNKNOWN, true),
                        place("test:other", UNKNOWN, true)),
                List.of(new SkyBody(
                        "test:moon",
                        "name",
                        UNKNOWN,
                        UNKNOWN,
                        Optional.of(new Orbit(moonAround, UNKNOWN, UNKNOWN, UNKNOWN, moonFacesUs)),
                        Optional.empty())),
                List.of()));
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                Object found = capability == PlaceSettings.class
                        ? settings
                        : capability == TimeKeeper.class
                                ? keeper
                                : capability == PlayerMovement.class
                                        ? movement
                                        : capability == PlayerTime.class ? playerTime : null;
                return Optional.ofNullable(found).map(capability::cast);
            }
        };
        module = new ClockModule(
                places,
                ours::contains,
                clocks,
                jumps,
                everySecond::add,
                worlds = new PlaceWorlds(
                        places, place -> CompletableFuture.completedFuture(null), log, () -> Instant.EPOCH),
                playerTime);
        module.start(new ModuleContext(capabilities, null, bus, scheduler, log));
        scheduler.runAll();
    }

    private void runEverySecond(FakeBody body) {
        everySecond.forEach(turn -> turn.accept(body));
    }

    @Test
    void theSavedJumpCapChangesTheMoonJump() {
        RealPlaceSettings low = new RealPlaceSettings();
        low.stored.put("multiversaltale:jump-cap", 5);
        startWith(low.settings);
        openMoon();

        assertThat(jumps.scales.get(MOON)).isCloseTo(3.03 * Math.sqrt(5 / 20.0), within(1e-9));

        RealPlaceSettings high = new RealPlaceSettings();
        high.stored.put("multiversaltale:jump-cap", 20);
        startWith(high.settings);
        openMoon();

        assertThat(jumps.scales.get(MOON)).isCloseTo(Math.sqrt(9.80665 / 1.62), within(1e-9));
    }

    private void openMoon() {
        worlds.open(places.all().stream()
                        .filter(place -> place.worldName().equals(MOON))
                        .findFirst()
                        .orElseThrow())
                .join();
    }

    private PlaceSheet place(String id, Fact<Double> dayLength, boolean floatingHere) {
        return place(id, dayLength, floatingHere, Optional.empty());
    }

    private PlaceSheet place(String id, Fact<Double> dayLength, boolean floatingHere, Optional<FixedSky> fixedSky) {
        return new PlaceSheet(
                id,
                "name",
                "terrain",
                "weather",
                id.equals("test:moon") ? known(1.62) : UNKNOWN,
                UNKNOWN,
                new Fact.Unknown<>("?"),
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                dayLength,
                UNKNOWN,
                floatingHere,
                List.<Body>of(),
                Map.<String, String>of(),
                new Fact.Unknown<>("?"),
                List.<PlanetWeather>of(),
                Starlight.DEFAULT,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                fixedSky);
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    @Test
    void enteringOpenSpaceShowsNightOnce() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        runEverySecond(body);

        assertThat(playerTime.shown).hasSize(1);
        // By night, or no stars are drawn.
        assertThat(playerTime.shown.getFirst().dayProgress()).isZero();
        assertThat(playerTime.cleared).isEmpty();

        // A second tick in the same world sends nothing.
        playerTime.shown.clear();
        runEverySecond(body);
        assertThat(playerTime.shown).isEmpty();
    }

    @Test
    void anotherOpenSpaceWorldSendsAgain() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        clocks.times.put(CLOUD, LocalDateTime.of(2001, 3, 4, 4, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(1);

        body.head = new Spot(CLOUD, 0, 0, 0);
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(2);
        assertThat(playerTime.cleared).isEmpty();
    }

    @Test
    void arrivingAtAPlanetClearsTheFixedSky() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(1);

        body.head = new Spot(MOON, 0, 0, 0);
        runEverySecond(body);
        assertThat(playerTime.cleared).containsExactly(who);
        assertThat(playerTime.shownWorld).doesNotContainKey(who);
    }

    @Test
    void eternalNightFloatingPlaceShowsMidnight() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        places = Places.withoutOwners(() -> new PlaceCatalog(
                List.of(place("test:fog", UNKNOWN, true, Optional.of(FixedSky.NIGHT))),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of()));
        capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                Object found = capability == PlaceSettings.class
                        ? settings
                        : capability == TimeKeeper.class
                                ? keeper
                                : capability == PlayerMovement.class
                                        ? movement
                                        : capability == PlayerTime.class ? playerTime : null;
                return Optional.ofNullable(found).map(capability::cast);
            }
        };
        module = new ClockModule(
                places,
                ours::contains,
                clocks,
                jumps,
                new Bodies() {
                    @Override
                    public void everySecond(Consumer<LivingBody> turn) {
                        everySecond.add(turn);
                    }
                },
                worlds = new PlaceWorlds(
                        places, place -> CompletableFuture.completedFuture(null), log, () -> Instant.EPOCH),
                playerTime);
        module.start(new ModuleContext(capabilities, null, bus, scheduler, log));
        scheduler.runAll();

        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        runEverySecond(body);

        assertThat(playerTime.shown).hasSize(1);
        assertThat(playerTime.shown.getFirst().dayProgress()).isEqualTo(0.0);
        assertThat(playerTime.cleared).isEmpty();
    }

    @Test
    void eternalDayNonFloatingPlaceShowsNoon() {
        floating = false;
        clocks.times.put(MOON, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        places = Places.withoutOwners(() -> new PlaceCatalog(
                List.of(place("test:moon", known(29.53), false, Optional.of(FixedSky.DAY))),
                List.of(new SkyBody(
                        "test:moon",
                        "name",
                        UNKNOWN,
                        UNKNOWN,
                        Optional.of(new Orbit(moonAround, UNKNOWN, UNKNOWN, UNKNOWN, moonFacesUs)),
                        Optional.empty())),
                List.of(),
                Optional.empty(),
                List.of()));
        capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                Object found = capability == PlaceSettings.class
                        ? settings
                        : capability == TimeKeeper.class
                                ? keeper
                                : capability == PlayerMovement.class
                                        ? movement
                                        : capability == PlayerTime.class ? playerTime : null;
                return Optional.ofNullable(found).map(capability::cast);
            }
        };
        module = new ClockModule(
                places,
                ours::contains,
                clocks,
                jumps,
                new Bodies() {
                    @Override
                    public void everySecond(Consumer<LivingBody> turn) {
                        everySecond.add(turn);
                    }
                },
                worlds = new PlaceWorlds(
                        places, place -> CompletableFuture.completedFuture(null), log, () -> Instant.EPOCH),
                playerTime);
        module.start(new ModuleContext(capabilities, null, bus, scheduler, log));
        scheduler.runAll();

        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(MOON, 0, 0, 0)).player(who);
        runEverySecond(body);

        assertThat(playerTime.shown).hasSize(1);
        assertThat(playerTime.shown.getFirst().dayProgress()).isEqualTo(0.5);
        assertThat(playerTime.cleared).isEmpty();
    }

    @Test
    void directTravelBetweenEternalDayAndNightReSends() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        clocks.times.put(CLOUD, LocalDateTime.of(2001, 3, 4, 4, 30));
        settings.realism = Realism.OFF;

        places = Places.withoutOwners(() -> new PlaceCatalog(
                List.of(
                        place("test:fog", UNKNOWN, false, Optional.of(FixedSky.DAY)),
                        place("test:cloud", UNKNOWN, false, Optional.of(FixedSky.NIGHT))),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of()));
        capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                Object found = capability == PlaceSettings.class
                        ? settings
                        : capability == TimeKeeper.class
                                ? keeper
                                : capability == PlayerMovement.class
                                        ? movement
                                        : capability == PlayerTime.class ? playerTime : null;
                return Optional.ofNullable(found).map(capability::cast);
            }
        };
        module = new ClockModule(
                places,
                ours::contains,
                clocks,
                jumps,
                new Bodies() {
                    @Override
                    public void everySecond(Consumer<LivingBody> turn) {
                        everySecond.add(turn);
                    }
                },
                worlds = new PlaceWorlds(
                        places, place -> CompletableFuture.completedFuture(null), log, () -> Instant.EPOCH),
                playerTime);
        module.start(new ModuleContext(capabilities, null, bus, scheduler, log));
        scheduler.runAll();

        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(1);
        assertThat(playerTime.shown.getFirst().dayProgress()).isEqualTo(0.5);

        body.head = new Spot(CLOUD, 0, 0, 0);
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(2);
        assertThat(playerTime.shown.get(1).dayProgress()).isEqualTo(0.0);
        assertThat(playerTime.cleared).isEmpty();
    }

    @Test
    void leavingTheServerForgetsThePlayer() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(1);

        bus.publish(new PlayerLeft(new PlayerInfo(who, "alice")));
        assertThat(playerTime.cleared).containsExactly(who);
    }

    @Test
    void showingAgainAfterRejoining() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(1);

        bus.publish(new PlayerLeft(new PlayerInfo(who, "alice")));
        assertThat(playerTime.cleared).containsExactly(who);

        playerTime.cleared.clear();
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(2);
    }

    @Test
    void twoPlayersInDifferentWorldsDoNotAffectEachOther() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        clocks.times.put(CLOUD, LocalDateTime.of(2001, 3, 4, 4, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId alice = players.join("alice").id();
        PlayerId bob = players.join("bob").id();
        FakeBody aliceBody = new FakeBody(new Spot(FOG, 0, 0, 0)).player(alice);
        FakeBody bobBody = new FakeBody(new Spot(CLOUD, 0, 0, 0)).player(bob);
        runEverySecond(aliceBody);
        runEverySecond(bobBody);

        assertThat(playerTime.shown).hasSize(2);
        assertThat(playerTime.shown.get(0).player()).isEqualTo(alice);
        assertThat(playerTime.shown.get(1).player()).isEqualTo(bob);
    }

    @Test
    void anotherModsWorldWithTheSameNameGetsNoFixedSky() {
        floating = true;
        clocks.times.put("test_other", LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot("test_other", 0, 0, 0)).player(who);
        runEverySecond(body);
        assertThat(playerTime.shown).isEmpty();
    }

    @Test
    void shutdownClearsEveryoneStillShown() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        runEverySecond(body);
        assertThat(playerTime.shown).hasSize(1);

        module.shutdown();
        assertThat(playerTime.cleared).containsExactly(who);
    }

    @Test
    void nothingSentInAWorldThatIsNotOurs() {
        floating = false;
        clocks.times.put(MOON, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        start();
        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(MOON, 0, 0, 0)).player(who);
        runEverySecond(body);
        assertThat(playerTime.shown).isEmpty();
    }

    /** Ground place with a fixed sky is not subject to the old open-space noon restart. */
    @Test
    void groundFixedSkyAtNoonDoesNotRestartPausedClock() {
        clocks.times.put("test_ground_day", LocalDateTime.of(2001, 3, 4, 12, 0));
        settings.realism = Realism.OFF;

        start();

        assertThat(clocks.stopped).doesNotContainKey("test_ground_day");
        assertThat(clocks.days.get("test_ground_day")).isEqualTo(OptionalDouble.empty());
    }

    /** An admin's pause of a ground fixed-sky place stays stopped; we never touch it. */
    @Test
    void groundFixedSkyAdminPauseStaysStopped() {
        clocks.times.put("test_ground_day", LocalDateTime.of(2001, 3, 4, 3, 30));
        clocks.stopped.put("test_ground_day", true);
        settings.realism = Realism.OFF;

        start();

        assertThat(clocks.stopped.get("test_ground_day")).isTrue();
        assertThat(clocks.days.get("test_ground_day")).isEqualTo(OptionalDouble.empty());
    }

    /** A ground place whose clock we stopped runs again once it gets a fixed sky. */
    @Test
    void groundFixedSkyPlaceWeStoppedRunsAgainAfterReload() throws Exception {
        // A ground place orbiting the main world: when the main world's speed is 0, we stop it.
        clocks.mainSpeed = OptionalDouble.of(0);
        clocks.times.put("test_ground_day", LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.REAL;

        PlaceCatalog[] catalog = {
            new PlaceCatalog(
                    List.of(
                            place("test:moon", known(29.53), false),
                            place("test:mars", known(4), false),
                            place("test:ground_day", known(1.0), false),
                            place("test:ground_night", UNKNOWN, false),
                            place("test:fog", UNKNOWN, true),
                            place("test:cloud", UNKNOWN, true),
                            place("test:other", UNKNOWN, true)),
                    List.of(
                            new SkyBody(
                                    "test:moon",
                                    "name",
                                    UNKNOWN,
                                    UNKNOWN,
                                    Optional.of(new Orbit(moonAround, UNKNOWN, UNKNOWN, UNKNOWN, moonFacesUs)),
                                    Optional.empty()),
                            new SkyBody(
                                    "test:ground_day",
                                    "name",
                                    UNKNOWN,
                                    UNKNOWN,
                                    Optional.of(new Orbit(SkyEvent.MAIN_WORLD, UNKNOWN, UNKNOWN, UNKNOWN, true)),
                                    Optional.empty())),
                    List.of()),
            null
        };
        Places reloadablePlaces = Places.withoutOwners(() -> catalog[0]);

        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                Object found = capability == PlaceSettings.class
                        ? settings
                        : capability == TimeKeeper.class
                                ? keeper
                                : capability == PlayerMovement.class
                                        ? movement
                                        : capability == PlayerTime.class ? playerTime : null;
                return Optional.ofNullable(found).map(capability::cast);
            }
        };

        PlaceWorlds worlds = new PlaceWorlds(
                reloadablePlaces, place -> CompletableFuture.completedFuture(null), log, () -> Instant.EPOCH);
        Bodies bodies = new Bodies() {
            @Override
            public void everySecond(Consumer<LivingBody> turn) {
                everySecond.add(turn);
            }
        };
        ClockModule module =
                new ClockModule(reloadablePlaces, ours::contains, clocks, jumps, bodies, worlds, playerTime);
        module.start(new ModuleContext(capabilities, null, bus, scheduler, log));
        scheduler.runAll();

        // We stopped it because the main world's speed is 0.
        assertThat(clocks.stopped.get("test_ground_day")).isTrue();

        // Reload: give it a fixed sky. The next turn lets it go.
        catalog[0] = new PlaceCatalog(
                List.of(
                        place("test:moon", known(29.53), false),
                        place("test:mars", known(4), false),
                        place("test:ground_day", UNKNOWN, false, Optional.of(FixedSky.DAY)),
                        place("test:ground_night", UNKNOWN, false),
                        place("test:fog", UNKNOWN, true),
                        place("test:cloud", UNKNOWN, true),
                        place("test:other", UNKNOWN, true)),
                List.of(new SkyBody(
                        "test:moon",
                        "name",
                        UNKNOWN,
                        UNKNOWN,
                        Optional.of(new Orbit(moonAround, UNKNOWN, UNKNOWN, UNKNOWN, moonFacesUs)),
                        Optional.empty())),
                List.of());
        reloadablePlaces.reload();
        scheduler.runAll();

        assertThat(clocks.stopped.get("test_ground_day")).isFalse();
    }

    /** A reload that swaps day for night re-sends the fixed sky to a player already there within a second. */
    @Test
    void reloadChangesFixedSkyReSendsWithinASecond() {
        PlaceCatalog[] catalog = {
            new PlaceCatalog(List.of(place("test:fog", UNKNOWN, false, Optional.of(FixedSky.DAY))), List.of())
        };
        Places reloadablePlaces = Places.withoutOwners(() -> catalog[0]);

        FakeScheduler scheduler = new FakeScheduler();
        RecordingLog log = new RecordingLog();
        FakePlaceSettings settings = new FakePlaceSettings();
        settings.realism = Realism.OFF;

        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                Object found = capability == PlaceSettings.class
                        ? settings
                        : capability == TimeKeeper.class
                                ? keeper
                                : capability == PlayerMovement.class
                                        ? movement
                                        : capability == PlayerTime.class ? playerTime : null;
                return Optional.ofNullable(found).map(capability::cast);
            }
        };

        PlaceWorlds worlds = new PlaceWorlds(
                reloadablePlaces, place -> CompletableFuture.completedFuture(null), log, () -> Instant.EPOCH);
        List<Consumer<LivingBody>> myTurns = new ArrayList<>();
        Bodies bodies = new Bodies() {
            @Override
            public void everySecond(Consumer<LivingBody> turn) {
                myTurns.add(turn);
            }
        };
        ClockModule module =
                new ClockModule(reloadablePlaces, ours::contains, clocks, jumps, bodies, worlds, playerTime);
        module.start(new ModuleContext(capabilities, null, bus, scheduler, log));

        PlayerId who = players.join("alice").id();
        FakeBody body = new FakeBody(new Spot(FOG, 0, 0, 0)).player(who);
        myTurns.forEach(turn -> turn.accept(body));
        assertThat(playerTime.shown).hasSize(1);
        assertThat(playerTime.shown.getFirst().dayProgress()).isEqualTo(0.5);
        playerTime.shown.clear();

        // Reload swaps the same place to eternal night.
        catalog[0] =
                new PlaceCatalog(List.of(place("test:fog", UNKNOWN, false, Optional.of(FixedSky.NIGHT))), List.of());
        reloadablePlaces.reload();

        myTurns.forEach(turn -> turn.accept(body));
        assertThat(playerTime.shown).hasSize(1);
        assertThat(playerTime.shown.getFirst().dayProgress()).isEqualTo(0.0);
        assertThat(playerTime.cleared).isEmpty();
    }

    private final DomainEventBus bus = new DomainEventBus(log);

    @Test
    void aClockThatStaysBrokenIsLoggedOnce() {
        clocks.broken = MOON;
        open(MOON);
        start();

        scheduler.runAll();
        scheduler.runAll();

        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);
    }
}
