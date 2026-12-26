package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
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
import net.ofatech.multiversaltale.application.place.PlaceWorlds;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;
import net.ofatech.multiversaltale.domain.ports.place.TimeKeeper;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.FakeWorldJumps;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ClockModuleTest {

    private static final Fact<Double> UNKNOWN = new Fact.Unknown<>("?");
    private static final String MOON = "test_moon";
    private static final String MARS = "test_mars";
    private static final String FOG = "test_fog";

    /** The first full moon. */
    private static final LocalDateTime FULL = LocalDateTime.of(1, 1, 2, 0, 0);

    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakeWorldJumps jumps = new FakeWorldJumps();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final RecordingLog log = new RecordingLog();
    private final Set<String> ours = new HashSet<>(Set.of(MOON, MARS, FOG));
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
    private final TimeKeeper keeper = world -> {
        keptTimes.add(world);
        return () -> keptTimes.remove(world);
    };
    private boolean floating;

    @Test
    void openSpaceStaysAtNoonAndItsTimeIsOurs() {
        floating = true;
        clocks.times.put(FOG, LocalDateTime.of(2001, 3, 4, 3, 30));
        settings.realism = Realism.OFF;

        start();

        assertThat(clocks.times.get(FOG)).isEqualTo(LocalDateTime.of(2001, 3, 4, 12, 0));
        assertThat(clocks.stopped).containsEntry(FOG, true);
        assertThat(keptTimes).containsExactly(FOG);

        module.shutdown();
        assertThat(keptTimes).isEmpty();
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

    private Consumer<LivingBody> everySecond;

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

        everySecond.accept(body);
        assertThat(asked.get(body.player())).isCloseTo(Math.sqrt(9.80665 / 1.62), within(1e-9));

        body.head = new Spot("elsewhere", 0, 0, 0);
        everySecond.accept(body);
        assertThat(asked.get(body.player())).isEqualTo(1);
    }

    private PlayerMovement movement;

    private void start() {
        places = Places.withoutOwners(() -> new PlaceCatalog(
                List.of(place("test:moon", known(29.53)), place("test:mars", known(4)), place("test:fog", UNKNOWN)),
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
                                : capability == PlayerMovement.class ? movement : null;
                return Optional.ofNullable(found).map(capability::cast);
            }
        };
        module = new ClockModule(
                places,
                ours::contains,
                clocks,
                jumps,
                turns -> everySecond = turns,
                worlds = new PlaceWorlds(
                        places, place -> CompletableFuture.completedFuture(null), log, () -> Instant.EPOCH));
        module.start(new ModuleContext(capabilities, null, null, scheduler, log));
        scheduler.runAll();
    }

    private PlaceSheet place(String id, Fact<Double> dayLength) {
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
                floating && id.equals("test:fog"),
                List.of());
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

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
