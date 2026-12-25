package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.Crater;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.NatureBlocks;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CratersTest {

    private static final Spot CRASH = new Spot("default", 10.4, 65, 10.4);

    private final FakeClock clock = new FakeClock();
    private final FakeSkyWorlds worlds = new FakeSkyWorlds();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final List<Spot> removed = new ArrayList<>();
    private final List<String> placed = new ArrayList<>();
    private final List<Instant> counted = new ArrayList<>();
    private String ground = "Soil_Dirt";
    private boolean loaded = true;
    private boolean oreLeft = true;
    private boolean byHand;
    private NatureBlocks.Changed answer = NatureBlocks.Changed.DONE;
    private Spot refused;
    private int asked;
    private final RecordingLog log = new RecordingLog();
    private Craters craters;
    private ModuleContext context;
    private final Deque<Double> rolls = new ArrayDeque<>();
    private final List<Spot> placedAt = new ArrayList<>();
    private Runnable onRemove = () -> {};
    private Runnable onCount = () -> {};
    private String throwsIn = "";

    private final NatureBlocks blocks = new NatureBlocks() {
        @Override
        public Changed remove(Spot block) {
            if (!worlds.canChange()) {
                return Changed.WRONG_THREAD;
            }
            asked++;
            if (block.world().equals(throwsIn)) {
                throw new AssertionError("block");
            }
            onRemove.run();
            if (block.equals(refused)) {
                return Changed.REFUSED;
            }
            if (answer == Changed.DONE) {
                removed.add(block);
            }
            return answer;
        }

        @Override
        public Changed place(Spot block, String id) {
            assertThat(counted).as("counted before placing").isNotEmpty();
            placed.add(id);
            placedAt.add(block);
            return answer;
        }
    };

    @BeforeEach
    void start() {
        worlds.open.add("default");
        settings.weatherBreaksBlocks = true;
        craters = new Craters(
                world -> byHand,
                worlds,
                block -> loaded ? Optional.of(ground) : Optional.empty(),
                now -> {
                    if (oreLeft) {
                        counted.add(now);
                        onCount.run();
                    }
                    return oreLeft;
                },
                clock,
                () -> rolls.isEmpty() ? 0 : rolls.poll());
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> type) {
                Object found = type == PlaceSettings.class ? settings : type == NatureBlocks.class ? blocks : null;
                return Optional.ofNullable(found).map(type::cast);
            }
        };
        context = new ModuleContext(capabilities, null, new DomainEventBus(new RecordingLog()), scheduler, log);
        craters.start(context);
    }

    private int strip(int most) {
        int[] taken = {0};
        worlds.tick(() -> craters.strip(
                new Spot("default", 10.4, 65, 10.4),
                6,
                most,
                (x, z) -> OptionalDouble.of(64),
                () -> true,
                count -> taken[0] += count));
        return taken[0];
    }

    /** Leaves in a world that is not the main one. */
    private void leaves() {
        worlds.main = "Home";
        ground = "Plant_Leaves_Oak";
    }

    @Test
    void aTornadoTakesNothingWhereNobodyIsNear() {
        leaves();
        craters.watchedBy(spot -> false);

        assertThat(strip(4)).isZero();
    }

    /** Every id of Hytale 0.8.3 that may be taken, and near ones that may not. */
    @ParameterizedTest
    @CsvSource({"hytale-wild-plants.txt, true", "hytale-near-plants.txt, false"})
    void aTornadoTakesOnlyLeavesAndWildPlants(String list, boolean taken) throws IOException {
        leaves();
        for (String block : Files.readAllLines(Path.of("src/test/resources", list))) {
            ground = block;
            removed.clear();

            assertThat(strip(4) > 0).as(block).isEqualTo(taken);
            assertThat(removed.isEmpty()).as(block).isEqualTo(!taken);
        }
        assertThat(placed).isEmpty();
        assertThat(counted).isEmpty();
    }

    @Test
    void aTornadoTakesAtMostWhatItIsAllowedAndOnlyOnTop() {
        leaves();

        assertThat(strip(3)).isEqualTo(3);
        assertThat(removed).hasSize(3).allSatisfy(at -> assertThat(at.y()).isBetween(64.0, 65.0));
        assertThat(strip(0)).isZero();
    }

    @Test
    void aTornadoStaysWithinItsReach() {
        leaves();
        // Far out on the first spot, so that rounding to the block could leave the reach.
        for (int i = 0; i < 100; i++) {
            rolls.add(i % 8 / 8.0);
            rolls.add(0.999999);
        }

        for (int i = 0; i < 6; i++) {
            strip(4);
        }

        assertThat(removed)
                .isNotEmpty()
                .allSatisfy(at -> assertThat(Math.hypot(at.x() + 0.5 - 10.4, at.z() + 0.5 - 10.4))
                        .isLessThanOrEqualTo(6));
    }

    @ParameterizedTest
    @CsvSource({"main", "no main", "switch", "stopped", "unloaded"})
    void aTornadoTakesNothingThen(String why) {
        leaves();
        switch (why) {
            case "main" -> worlds.main = "default";
            case "no main" -> worlds.mainUnloaded = true;
            case "switch" -> settings.weatherBreaksBlocks = false;
            case "stopped" -> craters.stop();
            default -> loaded = false;
        }

        assertThat(strip(4)).isZero();
        assertThat(asked).isZero();
    }

    @Test
    void theSwitchIsReadBeforeEveryBlockATornadoTakes() {
        leaves();
        onRemove = () -> settings.weatherBreaksBlocks = false;

        assertThat(strip(4)).isOne();
        assertThat(asked).isOne();
    }

    @ParameterizedTest
    @CsvSource({"BUSY", "REFUSED"})
    void whatATornadoIsRefusedIsNotTriedAgainLater(NatureBlocks.Changed refusal) {
        leaves();
        answer = refusal;

        assertThat(strip(4)).isZero();
        int tried = asked;
        ticks(50);

        assertThat(asked).isEqualTo(tried).isPositive();
        assertThat(removed).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"OFF", "NOT_LOADED"})
    void aTornadoAsksNoMoreOnceNothingCanChange(NatureBlocks.Changed refusal) {
        leaves();
        answer = refusal;

        assertThat(strip(4)).isZero();
        assertThat(asked).isOne();
    }

    @Test
    void aBlockThatThrowsUnderATornadoIsNoTurnsProblem() {
        leaves();
        throwsIn = "default";

        assertThat(strip(4)).isZero();
    }

    @Test
    void aChangeAskedForInTheWrongPlaceIsOurFaultAndSaidOnce() {
        leaves();
        answer = NatureBlocks.Changed.WRONG_THREAD;

        strip(4);
        strip(4);
        worlds.tick(() -> craters.hit(CRASH));
        ticks(50);

        assertThat(log.lines)
                .filteredOn(line -> line.contains("fault of MultiversalTale"))
                .hasSize(1);
        assertThat(asked).isOne();
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            clock.now = clock.now.plusMillis(100);
            scheduler.runAll();
        }
    }

    @Test
    void atMostThirtyBlocksAndEightATick() {
        worlds.tick(() -> craters.hit(CRASH));
        assertThat(removed).isEmpty();

        ticks(1);
        assertThat(removed).hasSize(8);
        ticks(20);
        assertThat(removed).hasSize(27).containsExactlyElementsOf(Crater.blocks(CRASH));
    }

    @Test
    void workThatHasNotRunIsNotHandedOverAgain() {
        worlds.queued = true;
        worlds.tick(() -> craters.hit(CRASH));

        ticks(5);
        worlds.run();

        assertThat(removed).hasSize(8);
    }

    @Test
    void offByDefaultNothingBreaks() {
        settings.weatherBreaksBlocks = false;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);

        assertThat(asked).isZero();
    }

    @Test
    void theSwitchIsReadAsEachBlockChanges() {
        worlds.tick(() -> craters.hit(CRASH));
        ticks(1);
        settings.weatherBreaksBlocks = false;
        ticks(5);
        settings.weatherBreaksBlocks = true;
        ticks(5);

        assertThat(removed).hasSize(8);
    }

    @Test
    void whatPeopleBuildWithIsLeftAlone() {
        ground = "Rock_Stone_Brick";
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);

        assertThat(asked).isZero();
        assertThat(placed).isEmpty();
        assertThat(counted).isEmpty();
    }

    @Test
    void oneToThreeOreOnTheFloorCountedBeforeItIsPlaced() {
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);

        assertThat(placed).containsExactly("Ore_Iron_Stone");
        assertThat(counted).hasSize(1);
    }

    @Test
    void noOreWithoutBudgetOrForACrashStartedByHand() {
        oreLeft = false;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);
        oreLeft = true;
        byHand = true;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);

        assertThat(removed).hasSize(54);
        assertThat(placed).isEmpty();
        assertThat(counted).isEmpty();
    }

    @Test
    void aRefusedBlockIsLeftAndTheRestWaitsASecond() {
        refused = Crater.blocks(CRASH).getFirst();
        worlds.tick(() -> craters.hit(CRASH));

        ticks(1);
        ticks(9);
        assertThat(asked).isEqualTo(1);
        ticks(20);

        assertThat(removed).hasSize(26).doesNotContain(refused);
        assertThat(placed).hasSize(1);
    }

    @Test
    void aRefusedFloorGivesNoOre() {
        refused = Crater.blocks(CRASH).getLast();
        worlds.tick(() -> craters.hit(CRASH));
        ticks(40);

        assertThat(placed).isEmpty();
        assertThat(counted).isEmpty();
    }

    @Test
    void fiveRefusalsAtTheStartGiveTheCraterUp() {
        answer = NatureBlocks.Changed.REFUSED;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(400);

        assertThat(asked).isEqualTo(5);
    }

    @Test
    void refusalsAfterSomethingBrokeDoNotGiveTheCraterUp() {
        worlds.tick(() -> craters.hit(CRASH));
        ticks(1);
        answer = NatureBlocks.Changed.REFUSED;
        ticks(400);

        assertThat(asked).isEqualTo(27);
    }

    @Test
    void aBusyTickIsTriedAgain() {
        answer = NatureBlocks.Changed.BUSY;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(3);
        answer = NatureBlocks.Changed.DONE;
        ticks(20);

        assertThat(removed).hasSize(27);
    }

    @Test
    void anUnloadedAreaDropsTheCraterForGood() {
        worlds.tick(() -> craters.hit(CRASH));
        ticks(1);
        loaded = false;
        ticks(1);
        loaded = true;
        ticks(20);

        assertThat(removed).hasSize(8);
    }

    @Test
    void aRefusalForUnloadedOrTurnedOffDropsTheCraterToo() {
        for (NatureBlocks.Changed gone : List.of(NatureBlocks.Changed.NOT_LOADED, NatureBlocks.Changed.OFF)) {
            answer = gone;
            worlds.tick(() -> craters.hit(CRASH));
            ticks(2);
            answer = NatureBlocks.Changed.DONE;
            ticks(20);
        }

        assertThat(removed).isEmpty();
    }

    @Test
    void aClosedWorldDropsTheCraterAlsoWhenItOpensAgain() {
        worlds.queued = true;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(1);
        worlds.openings.put("default", 2L);
        ticks(1);
        worlds.run();
        worlds.queued = false;
        ticks(20);

        assertThat(removed).isEmpty();
    }

    @Test
    void aCrashWhileCratersAreOffLeavesNothingLater() {
        settings.weatherBreaksBlocks = false;
        worlds.tick(() -> craters.hit(CRASH));
        settings.weatherBreaksBlocks = true;
        ticks(20);

        assertThat(asked).isZero();
    }

    @Test
    void aWorldThatIsGoneOrNewBeforeTheFirstTickIsNotDug() {
        worlds.tick(() -> craters.hit(CRASH));
        worlds.open.clear();
        ticks(1);
        worlds.open.add("default");
        ticks(5);
        assertThat(asked).isZero();

        worlds.tick(() -> craters.hit(CRASH));
        worlds.openings.put("default", 2L);
        ticks(5);
        assertThat(asked).isZero();
    }

    @Test
    void aStoppingServerDropsTheCrater() {
        worlds.queued = true;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(1);
        craters.stop();
        worlds.run();
        worlds.tick(() -> craters.hit(CRASH));
        ticks(5);

        assertThat(removed).isEmpty();
    }

    @Test
    void theOreIsCountedBeforeAnythingIsHandedToTheWorld() {
        worlds.tick(() -> craters.hit(CRASH));
        ticks(4);
        assertThat(removed).hasSize(27);
        worlds.queued = true;

        ticks(1);

        assertThat(counted).hasSize(1);
        assertThat(placed).isEmpty();
    }

    @Test
    void theSwitchGoingOffInsideAStepStopsItAtThatBlock() {
        onRemove = () -> settings.weatherBreaksBlocks = false;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(5);

        assertThat(removed).hasSize(1);
    }

    @Test
    void theSwitchGoingOffBetweenTheCountAndTheOrePlacesNone() {
        onCount = () -> settings.weatherBreaksBlocks = false;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);

        assertThat(counted).hasSize(1);
        assertThat(placed).isEmpty();
    }

    @Test
    void theSwitchOffWhenTheDiggingEndsCountsNothing() {
        worlds.tick(() -> craters.hit(CRASH));
        ticks(4);
        settings.weatherBreaksBlocks = false;
        ticks(5);

        assertThat(counted).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"0, 1, Ore_Iron_Stone", "0.5, 2, Ore_Silver_Stone", "0.99, 3, Ore_Gold_Stone"})
    void oneToThreeOreOfEachKindLiesWhereWeDug(double roll, int count, String kind) {
        rolls.add(roll);
        double kindRoll = kind.contains("Iron") ? 0.79 : kind.contains("Silver") ? 0.94 : 0.96;
        for (int i = 0; i < count; i++) {
            rolls.add(kindRoll);
        }
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);

        assertThat(placed).hasSize(count).containsOnly(kind);
        assertThat(placedAt).doesNotHaveDuplicates().allMatch(at -> removed.contains(at) && Crater.floor(CRASH, at));
    }

    @Test
    void atMostFourCratersWaitInAWorld() {
        for (int i = 0; i < 6; i++) {
            worlds.tick(() -> craters.hit(CRASH));
        }
        ticks(60);

        assertThat(removed).hasSize(4 * 27);
    }

    @Test
    void aCraterThatThrowsKeepsNoOtherWorldWaiting() {
        worlds.open.add("aaa");
        throwsIn = "aaa";
        worlds.tick(() -> craters.hit(new Spot("aaa", 10.4, 65, 10.4)));
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);
        assertThat(removed).hasSize(27);

        throwsIn = "";
        worlds.tick(() -> craters.hit(new Spot("aaa", 10.4, 65, 10.4)));
        ticks(20);
        assertThat(removed).hasSize(54);
    }

    @Test
    void tenSecondsOfNothingButBusyGivesTheCraterUp() {
        answer = NatureBlocks.Changed.BUSY;
        worlds.tick(() -> craters.hit(CRASH));
        worlds.tick(() -> craters.hit(CRASH));
        ticks(99);
        assertThat(asked).isEqualTo(99);
        ticks(2);
        answer = NatureBlocks.Changed.DONE;
        ticks(30);

        assertThat(removed).hasSize(27);
    }

    @Test
    void aChangeThatWorksStartsTheBusyCountAgain() {
        answer = NatureBlocks.Changed.BUSY;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(80);
        answer = NatureBlocks.Changed.DONE;
        ticks(1);
        answer = NatureBlocks.Changed.BUSY;
        ticks(80);
        answer = NatureBlocks.Changed.DONE;
        ticks(20);

        assertThat(removed).hasSize(27);
    }

    @Test
    void aSecondStartForgetsTheCratersOfTheFirst() {
        worlds.queued = true;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(1);
        craters.start(context);
        worlds.run();
        worlds.queued = false;
        ticks(20);

        assertThat(removed).isEmpty();
    }

    @Test
    void cratersOfAnEarlierStartTakeNoWaitingPlace() {
        for (int i = 0; i < 4; i++) {
            worlds.tick(() -> craters.hit(CRASH));
        }
        craters.start(context);
        worlds.tick(() -> craters.hit(CRASH));
        ticks(20);

        assertThat(removed).hasSize(27);
    }

    @Test
    void nothingIsKeptForAWorldThatIsGone() {
        worlds.tick(() -> craters.hit(CRASH));
        worlds.open.clear();
        ticks(2);

        assertThat(craters.waitingWorlds()).isZero();
    }

    @Test
    void aCraterHandedOverThatNeverRunsIsHandedAgainAfterFiveSecondsAndTheOldOneDoesNothing() {
        worlds.tick(() -> craters.hit(CRASH));
        worlds.queued = true;
        ticks(1);
        ticks(49);
        assertThat(worlds.waiting()).isOne();

        ticks(1);
        assertThat(worlds.waiting()).isEqualTo(2);
        worlds.runOne();
        assertThat(removed).isEmpty();
        worlds.runOne();

        assertThat(removed).hasSize(8);
    }

    @Test
    void aCraterTheWorldDoesNotTakeOnIsHandedAgainAtTheNextTick() {
        worlds.tick(() -> craters.hit(CRASH));
        worlds.refuses = true;
        ticks(1);
        worlds.refuses = false;

        ticks(1);

        assertThat(removed).hasSize(8);
    }

    @Test
    void afterAChangeInTheWrongPlaceNothingIsHandedOverAgainUntilARestart() {
        answer = NatureBlocks.Changed.WRONG_THREAD;
        worlds.tick(() -> craters.hit(CRASH));
        ticks(1);
        answer = NatureBlocks.Changed.DONE;

        worlds.tick(() -> craters.hit(CRASH));
        ticks(50);
        assertThat(strip(4)).isZero();
        assertThat(removed).isEmpty();

        craters.start(context);
        worlds.tick(() -> craters.hit(CRASH));
        ticks(1);
        assertThat(removed).hasSize(8);
    }
}
