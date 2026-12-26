package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import net.ofatech.multiversaltale.api.MultiversalTaleEvents;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.component.Turn;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.event.WeatherStruck;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.WeatherKind;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.NatureBlocks;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StormModuleTest {

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeClock clock = new FakeClock();
    private final FakeMessenger messenger = new FakeMessenger();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeBody body = new FakeBody(new Spot("default", 0, 70, 0));
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private Optional<String> shown = Optional.of(PlanetWeather.STORM);
    /** 0 marks at every chance, right beside the column's middle when 0.5. */
    private double roll = 0.5;

    private double chance = 0;
    private boolean fullRoom;
    private Places places;
    private final RecordingLog kindLog = new RecordingLog();
    private final WeatherKinds kinds = new WeatherKinds(kindLog, () -> this.nanos);
    private long nanos;
    private FakeSkyWorlds worlds;
    private boolean modRuns = true;
    private long started = 1;
    private boolean pruneFails;
    private final RecordingLog moduleLog = new RecordingLog();
    private StormModule module;
    private ModuleContext context;
    private int looks;
    private final FakeScheduler scheduler = new FakeScheduler();
    private final List<Spot> broken = new ArrayList<>();
    private String standing = "Soil_Dirt";
    private final List<Instant> brokenAt = new ArrayList<>();
    private final NatureBlocks blocks = new NatureBlocks() {
        @Override
        public Changed remove(Spot block) {
            if (wrongThread || !worlds.canChange()) {
                return Changed.WRONG_THREAD;
            }
            broken.add(block);
            brokenAt.add(clock.now);
            return Changed.DONE;
        }

        @Override
        public Changed place(Spot block, String id) {
            return Changed.DONE;
        }
    };

    private boolean wrongThread;
    private Consumer<PlayerId> revived = player -> {};

    @TempDir
    private Path folder;

    @BeforeEach
    void start() {
        settings.weatherHurts = true;
        places = Places.withoutOwners(() -> new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load());
        worlds = new FakeSkyWorlds("Home");
        worlds.open.add("default");
        Craters craters =
                new Craters(world -> false, worlds, block -> Optional.of(standing), now -> false, clock, () -> 0);
        module = new StormModule(
                world -> {
                    looks++;
                    return shown;
                },
                places,
                (player, head) -> fullRoom,
                messenger,
                (player, key) -> key,
                clock,
                new Bodies() {
                    @Override
                    public void everySecond(Consumer<LivingBody> turn) {
                        turns.add(who -> worlds.tick(() -> turn.accept(who)));
                    }

                    @Override
                    public void onRevived(Consumer<PlayerId> gone) {
                        revived = gone;
                    }
                },
                craters,
                this::random,
                kinds,
                worlds,
                events::publish,
                world -> started,
                new ModLookup() {
                    @Override
                    public boolean isLoaded(String modId) {
                        return true;
                    }

                    @Override
                    public boolean runs(Object code) {
                        if (pruneFails) {
                            throw new IllegalStateException("plugins");
                        }
                        return modRuns;
                    }
                });
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> type) {
                Object found = type == PlaceSettings.class ? settings : type == NatureBlocks.class ? blocks : null;
                return Optional.ofNullable(found).map(type::cast);
            }
        };
        context = new ModuleContext(capabilities, null, events, scheduler, moduleLog);
        module.setup(context);
        module.start(context);
    }

    private int draws;

    /** The first draw of a turn is the chance, the next two the place. */
    private double random() {
        return draws++ % 3 == 0 ? chance : roll;
    }

    private void seconds(int count) {
        seconds(count, body);
    }

    private void seconds(int count, FakeBody who) {
        for (int i = 0; i < count; i++) {
            clock.now = clock.now.plusSeconds(1);
            draws = 0;
            turns.forEach(turn -> turn.accept(who));
            later();
        }
    }

    private final Map<FakeScheduler.Entry, Instant> waitingSince = new HashMap<>();

    private void later() {
        for (FakeScheduler.Entry entry : scheduler.entries) {
            if (entry.period == null && !entry.cancelled) {
                Instant due =
                        waitingSince.computeIfAbsent(entry, one -> clock.now).plus(entry.delay);
                if (!clock.now.isBefore(due)) {
                    entry.cancelled = true;
                    entry.work.run();
                }
            }
        }
    }

    private void move(double x, double y) {
        Spot head = body.head;
        body.head = new Spot(head.world(), head.x() + x, head.y() + y, head.z());
    }

    @Test
    void aMeteorLeavesACraterWhereItCrashed() {
        settings.weatherBreaksBlocks = true;
        shown = Optional.of(PlanetWeather.METEORS);

        seconds(67);
        scheduler.runAll();

        assertThat(broken).hasSize(8);
    }

    @Test
    void aCraterIsNotDugOnceNobodyIsWithin96Blocks() {
        settings.weatherBreaksBlocks = true;
        shown = Optional.of(PlanetWeather.METEORS);
        seconds(67);

        move(500, 0);
        shown = Optional.empty();
        seconds(1);
        scheduler.runAll();

        assertThat(broken).isEmpty();
    }

    @Test
    void aMarkedStrikeDoesNotComeOnceNobodyIsWithin96Blocks() {
        List<WeatherStruck> published = new ArrayList<>();
        events.subscribe(WeatherStruck.class, published::add);
        seconds(61);
        chance = 1;

        move(500, 0);
        seconds(5);
        sweep();

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
        assertThat(published).isEmpty();
    }

    @Test
    void lightningLeavesNoCrater() {
        settings.weatherBreaksBlocks = true;

        seconds(80);
        scheduler.runAll();

        assertThat(body.shown).contains(LivingBody.Sign.STRIKE);
        assertThat(broken).isEmpty();
    }

    @Test
    void nothingIsDugAfterShutdown() {
        settings.weatherBreaksBlocks = true;
        shown = Optional.of(PlanetWeather.METEORS);
        seconds(67);

        module.shutdown();
        scheduler.runAll();

        assertThat(broken).isEmpty();
    }

    @Test
    void nothingHitsInTheFirstMinuteAndAWarningComesAtOnce() {
        seconds(1);
        assertThat(messenger.textsTo(body.player())).containsExactly("multiversaltale.sky.storm.danger");

        seconds(59);
        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();

        seconds(8);
        assertThat(body.shown).contains(LivingBody.Sign.MARK, LivingBody.Sign.STRIKE);
        assertThat(body.struck).isPositive();
        assertThat(messenger.textsTo(body.player())).hasSize(1);
    }

    @Test
    void theHitComesThreeSecondsAfterTheMarkAndAtMostAQuarterInFive() {
        seconds(61);
        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);

        seconds(2);
        assertThat(body.struck).isZero();
        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
        seconds(1);
        assertThat(body.struck).isEqualTo(0.25);

        seconds(4);
        assertThat(body.struck).isEqualTo(0.25);
    }

    @Test
    void aSpotFarFromThePlayerDoesNotHurt() {
        roll = 0.99;

        seconds(80);

        assertThat(body.shown).contains(LivingBody.Sign.STRIKE);
        assertThat(body.struck).isZero();
    }

    @Test
    void theRoofAndTheRoomAreLookedAtWhenItHits() {
        seconds(61);
        body.openSky = false;
        seconds(3);
        assertThat(body.struck).isZero();

        body.openSky = true;
        seconds(10);
        double after = body.struck;
        assertThat(after).isPositive();
        fullRoom = true;
        seconds(20);
        assertThat(body.struck).isEqualTo(after);
    }

    @Test
    void theDeadAndTheProtectedAreLeftAloneAndStartOverAfterwards() {
        seconds(30);
        body.dead = true;
        seconds(40);
        assertThat(body.struck).isZero();

        body.dead = false;
        seconds(60);
        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player())).hasSize(2);

        body.canBeHurt = false;
        seconds(20);
        assertThat(body.struck).isZero();
    }

    @Test
    void comingBackStartsTheMinuteAgain() {
        seconds(50);
        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
        seconds(50);
        assertThat(body.struck).isZero();

        clock.now = clock.now.plusSeconds(10);
        seconds(50);
        assertThat(body.struck).isZero();
    }

    @Test
    void withHurtingOffOrOtherWeatherThereIsNoStrikeAndNoTalkOfDanger() {
        settings.weatherHurts = false;
        seconds(100);
        settings.weatherHurts = true;
        shown = Optional.empty();
        seconds(100);
        shown = Optional.of(PlanetWeather.AURORA);
        seconds(100);

        assertThat(messenger.sent).isEmpty();
        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();
    }

    @Test
    void aMarkedSpotDoesNotHitOnceTheWeatherIsGone() {
        seconds(61);
        shown = Optional.empty();
        seconds(5);
        shown = Optional.of(PlanetWeather.STORM);
        seconds(5);

        assertThat(body.struck).isZero();
    }

    @Test
    void anOldMarkDoesNotStrikeThePlayerWhoComesBack() {
        seconds(61);
        chance = 1;
        clock.now = clock.now.plusSeconds(100);

        seconds(70);

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
    }

    @Test
    void nothingStrikesAColumnThatIsNotLoaded() {
        body.loaded = false;

        seconds(100);

        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();
    }

    @Test
    void aMarkThatCouldNotBeShownNeverHits() {
        body.canShow = false;
        seconds(61);
        body.canShow = true;
        chance = 1;
        seconds(10);

        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();
    }

    @Test
    void aMarkThatFailedToShowNeverHits() {
        seconds(60);
        body.showBroken = new IllegalStateException("no particles");
        assertThatThrownBy(() -> seconds(1)).isSameAs(body.showBroken);
        body.showBroken = null;
        chance = 1;
        seconds(10);

        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();
    }

    @Test
    void aLaterPlayerIsNotHitByTheOldMarkOfAnother() {
        seconds(61);
        chance = 1;
        clock.now = clock.now.plusSeconds(30);
        FakeBody later = new FakeBody(new Spot("default", 0, 70, 0));
        body.shown.clear();

        seconds(70, later);

        assertThat(later.shown).isEmpty();
        assertThat(later.struck).isZero();
    }

    @Test
    void hurtingSwitchedOffTakesTheWaitingMarkAway() {
        seconds(61);
        settings.weatherHurts = false;
        seconds(5);
        settings.weatherHurts = true;
        seconds(10);

        assertThat(body.struck).isZero();
    }

    @Test
    void theStormEndingTakesTheWaitingMarkAway() {
        seconds(61);
        shown = Optional.empty();
        seconds(30);

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
        assertThat(body.struck).isZero();
    }

    @Test
    void anotherWorldStartsTheMinuteAgain() {
        seconds(61);
        body.head = new Spot("elsewhere", 0, 70, 0);
        seconds(59);

        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @ParameterizedTest
    @CsvSource({"3, 0.14, true", "3, 0.16, false", "0.1, 0.004, true", "0.1, 0.006, false"})
    void theSheetsStrengthSaysHowOftenASpotIsMarked(double strength, double draw, boolean marks) throws IOException {
        Files.writeString(folder.resolve("moon.json"), """
                { "planetWeather": [ { "kind": "multiversaltale:storm", "everyDays": 20, "strength": %s } ] }
                """.formatted(strength));
        places.reload();
        String moon = places.all().stream()
                .filter(place -> !place.planetWeather().isEmpty())
                .findFirst()
                .orElseThrow()
                .worldName();
        body.head = new Spot(moon, 0, 70, 0);
        chance = draw;

        seconds(61);

        assertThat(body.shown.contains(LivingBody.Sign.MARK)).isEqualTo(marks);
    }

    @Test
    void meteorsFallWithoutHarmOrWarningWhileHurtingIsOff() {
        settings.weatherHurts = false;
        shown = Optional.of(PlanetWeather.METEORS);
        roll = 0;

        seconds(5);
        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR);
        move(24, 0);
        seconds(1);

        assertThat(body.shown).contains(LivingBody.Sign.CRASH);
        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player())).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"0.5, 3.9, true", "0.5, 4.1, false", "0.99999, 3.9, true"})
    void aMeteorCrashesFarOffFiveSecondsAfterItsMarkAndHurtsWithinFour(double draw, double beside, boolean hurts) {
        shown = Optional.of(PlanetWeather.METEORS);
        roll = draw;
        seconds(60);
        assertThat(messenger.textsTo(body.player())).containsExactly("multiversaltale.sky.meteors.danger");
        assertThat(body.shown).isEmpty();
        seconds(1);
        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR);
        chance = 1;

        // A far one: 24 blocks away at the least and 64 at the most; walked, not jumped.
        double way = 24 + (draw - 0.25) / 0.75 * 40 - beside;
        for (int i = 0; i < 4; i++) {
            move(Math.cos(draw * 2 * Math.PI) * way / 4, 0);
            seconds(1);
        }
        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR);
        seconds(1);

        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR, LivingBody.Sign.CRASH);
        assertThat(body.struck).isEqualTo(hurts ? 0.25 : 0);
        assertThat(body.struckBy).isEqualTo(hurts ? "multiversaltale.death.meteor" : null);
    }

    @ParameterizedTest
    @CsvSource({"true, 0, 0", "true, 0.2, 6.4", "true, 0.25, 24", "true, 0.625, 44", "false, 0, 24", "false, 0.2, 32"})
    void aQuarterOfTheMeteorsLandCloseAndOnlyWhileTheyCanHurt(boolean harm, double draw, double far) {
        settings.weatherHurts = harm;
        shown = Optional.of(PlanetWeather.METEORS);
        roll = draw;
        List<Double> marked = new ArrayList<>();
        body.terrain = (x, z) -> {
            marked.add(Math.hypot(x, z));
            return 69;
        };
        seconds(harm ? 61 : 1);
        chance = 1;
        seconds(1);

        assertThat(marked).isNotEmpty().allSatisfy(at -> assertThat(at).isCloseTo(far, within(1e-6)));
    }

    @Test
    void aMeteorThatCouldNotBeShownNeverCrashes() {
        shown = Optional.of(PlanetWeather.METEORS);
        body.canShow = false;
        seconds(61);
        body.canShow = true;
        chance = 1;
        seconds(10);

        assertThat(body.shown).isEmpty();
    }

    @Test
    void theMarkOfAStormNeverStrikesAsAMeteor() {
        seconds(61);
        shown = Optional.of(PlanetWeather.METEORS);
        chance = 1;
        seconds(70);

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player()))
                .containsExactly("multiversaltale.sky.storm.danger", "multiversaltale.sky.meteors.danger");
    }

    @Test
    void whoCannotBeHurtStillSeesMeteorsAndIsWarnedAfterwards() {
        shown = Optional.of(PlanetWeather.METEORS);
        roll = 0;
        body.canBeHurt = false;
        seconds(2);
        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR);
        assertThat(messenger.textsTo(body.player())).isEmpty();

        body.canBeHurt = true;
        seconds(1);

        assertThat(messenger.textsTo(body.player())).containsExactly("multiversaltale.sky.meteors.danger");
    }

    @ParameterizedTest
    @CsvSource({"0.14, true", "0.16, false"})
    void meteorsTakeTheirOwnStrengthFromTheSheet(double draw, boolean marks) throws IOException {
        Files.writeString(folder.resolve("moon.json"), """
                { "planetWeather": [ { "kind": "multiversaltale:storm", "everyDays": 20, "strength": 0.1 },
                  { "kind": "multiversaltale:meteors", "everyDays": 20, "strength": 3 } ] }
                """);
        places.reload();
        String moon = places.all().stream()
                .filter(place -> !place.planetWeather().isEmpty())
                .findFirst()
                .orElseThrow()
                .worldName();
        body.head = new Spot(moon, 0, 70, 0);
        shown = Optional.of(PlanetWeather.METEORS);
        chance = draw;

        seconds(61);

        assertThat(body.shown.contains(LivingBody.Sign.METEOR)).isEqualTo(marks);
    }

    @Test
    void whoBecomesHurtableAgainUnderMeteorsGetsAFreshMinute() {
        shown = Optional.of(PlanetWeather.METEORS);
        seconds(2);
        body.canBeHurt = false;
        seconds(2);
        body.canBeHurt = true;
        seconds(1);

        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @Test
    void aLightningMarkNeverCrashesAsAMeteorWhenHurtingIsSwitchedOff() {
        seconds(61);
        chance = 1;
        settings.weatherHurts = false;
        shown = Optional.of(PlanetWeather.METEORS);
        seconds(4);

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
    }

    @Test
    void aTeleportStartsTheMinuteAgain() {
        seconds(61);
        body.teleported = OptionalLong.of(7);
        seconds(59);

        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @Test
    void onlyANewTeleportCounts() {
        body.teleported = OptionalLong.of(7);
        seconds(30);
        assertThat(messenger.textsTo(body.player())).hasSize(1);

        body.teleported = OptionalLong.of(8);
        seconds(30);

        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @Test
    void howFarSomebodyMovedSaysNothing() {
        for (int i = 0; i < 5; i++) {
            move(100, 40);
            seconds(1);
        }

        assertThat(messenger.textsTo(body.player())).hasSize(1);
    }

    @Test
    void nothingIsKeptAboutAPlayerWhoIsGone() {
        seconds(1);
        scheduler.runAll();
        assertThat(module.kept()).isOne();

        clock.now = clock.now.plusSeconds(3);
        scheduler.runAll();

        assertThat(module.kept()).isZero();
    }

    @Test
    void aWarningThatCouldNotBeSentIsSentAgainAndTheMinuteCountsFromThere() {
        messenger.broken = true;
        assertThatThrownBy(() -> seconds(1)).hasMessage("no chat");
        messenger.broken = false;

        seconds(60);

        assertThat(messenger.textsTo(body.player())).hasSize(1);
        assertThat(body.shown).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"1500, true", "1501, false"})
    void aSpotStrikesOnlyLittleAfterItsTime(long late, boolean strikes) {
        seconds(61);
        chance = 1;
        // Marked at second 61, due at 64. Looked at again just before, so the player was not away.
        seconds(1);
        clock.now = clock.now.plusMillis(900);
        seconds(1);
        clock.now = clock.now.plusMillis(late + 100 - 1000);
        seconds(1);

        assertThat(body.struck > 0).isEqualTo(strikes);
    }

    @Test
    void aTurnLeftBehindAfterShutdownDoesNothingAlsoAfterAnotherStart() {
        seconds(1);
        module.shutdown();
        looks = 0;
        seconds(70);
        assertThat(looks).isZero();
        assertThat(module.kept()).isZero();

        module.start(context);
        seconds(1);

        assertThat(looks).isOne();
    }

    @Test
    void aSecondStartLeavesNoSweeperOrListenerBehind() {
        AtomicInteger open = new AtomicInteger();
        MultiversalTaleEvents counting = new MultiversalTaleEvents() {
            @Override
            public <E extends DomainEvent> Subscription subscribe(Class<E> type, Consumer<? super E> listener) {
                open.incrementAndGet();
                return open::decrementAndGet;
            }
        };
        ModuleContext again = new ModuleContext(context.capabilities(), null, counting, scheduler, new RecordingLog());

        module.start(again);
        module.start(again);
        module.shutdown();

        assertThat(scheduler.entries).allMatch(entry -> entry.cancelled);
        assertThat(open).hasValue(0);
    }

    @Test
    void joiningStartsTheMinuteAgainEvenIfALastTurnBroughtTheOldStayBack() {
        seconds(61);
        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
        seconds(1);

        events.publish(new PlayerJoined(new PlayerInfo(body.player(), "Ana")));
        seconds(1);

        // The first, the one to the leaving connection, and the returned player's own.
        assertThat(messenger.textsTo(body.player())).hasSize(3);
        assertThat(body.struck).isZero();
    }
    /** Stands where the column is. */
    @Test
    void aTornadoTakesNoLeavesWhileItIsYoungThenFourAStepAndTwoHundredInAll() {
        settings.weatherBreaksBlocks = true;
        standing = "Plant_Leaves_Oak";
        tornado();

        // The first turn makes the column.
        seconds(10);
        assertThat(broken).isEmpty();
        seconds(1);
        assertThat(broken).hasSize(4);
        seconds(1);
        assertThat(broken).hasSize(8);
        seconds(60);
        assertThat(broken).hasSize(200);
        // The next column starts afresh.
        seconds(110);
        assertThat(broken.size()).isGreaterThan(200);
    }

    @Test
    void leavesGoWhetherOrNotTheTornadoMayHurtButNotOnceTheEventEnds() {
        settings.weatherBreaksBlocks = true;
        settings.weatherHurts = false;
        standing = "Plant_Leaves_Oak";
        tornado();
        seconds(12);
        int taken = broken.size();
        assertThat(taken).isPositive();

        shown = Optional.empty();
        seconds(5);
        scheduler.runAll();

        assertThat(broken).hasSize(taken);
    }

    @Test
    void aDustStormDoesNothingToPlayersOrBlocksWithBothSwitchesOn() {
        settings.weatherBreaksBlocks = true;
        standing = "Plant_Leaves_Oak";
        shown = Optional.of(PlanetWeather.DUST_STORM);

        seconds(200);
        scheduler.runAll();

        assertThat(body.struck).isZero();
        assertThat(body.harm).isEmpty();
        assertThat(body.slowed).isZero();
        assertThat(body.shown).isEmpty();
        assertThat(broken).isEmpty();
        assertThat(messenger.sent).isEmpty();
    }

    private void follow(int count) {
        for (int i = 0; i < count; i++) {
            if (!body.columns.isEmpty()) {
                Spot column = body.columns.getLast();
                body.head = new Spot(column.world(), column.x(), body.head.y(), column.z());
            }
            seconds(1);
        }
    }

    private void tornado() {
        shown = Optional.of(PlanetWeather.TORNADO);
        // The column comes straight at where the player stands.
        roll = 0.5;
    }

    @Test
    void aTornadoIsSeenFortyBlocksOffAndComesSlowly() {
        tornado();
        Spot start = body.head;

        seconds(3);

        assertThat(body.columns).hasSize(3);
        assertThat(flat(body.columns.get(0), start)).isCloseTo(40, within(0.01));
        assertThat(flat(body.columns.get(2), start)).isCloseTo(38.4, within(0.01));
        assertThat(flat(body.columns.get(0), body.columns.get(1))).isCloseTo(0.8, within(0.01));
        assertThat(body.shown).filteredOn(sign -> sign == LivingBody.Sign.MARK).hasSize(6);
    }

    @Test
    void aTornadoHurtsAndSlowsOnlyAfterTheMinuteAndOnceInFiveSeconds() {
        tornado();

        follow(60);
        assertThat(body.struck).isZero();
        assertThat(body.slowed).isZero();

        follow(11);
        assertThat(body.struck).isEqualTo(0.75);
        assertThat(body.struckBy).isEqualTo("multiversaltale.death.tornado");
        assertThat(body.slowed).isEqualTo(11);
    }

    @ParameterizedTest
    @CsvSource({"5.9, true", "6.1, false"})
    void aTornadoReachesSixBlocks(double aside, boolean hurts) {
        tornado();
        follow(70);
        double before = body.struck;
        for (int i = 0; i < 10; i++) {
            Spot column = body.columns.getLast();
            Spot earlier = body.columns.get(body.columns.size() - 2);
            // Where the column will be in a second, and then to its side.
            double dx = column.x() - earlier.x();
            double dz = column.z() - earlier.z();
            double side = aside / Math.hypot(dx, dz);
            body.head =
                    new Spot(column.world(), column.x() + dx - dz * side, body.head.y(), column.z() + dz + dx * side);
            seconds(1);
        }

        assertThat(body.struck > before).isEqualTo(hurts);
    }

    @ParameterizedTest
    @CsvSource({"roof", "room", "switch", "creative", "dead"})
    void theProtectedAreNotHurtByATornado(String protection) {
        tornado();
        body.openSky = !protection.equals("roof");
        fullRoom = protection.equals("room");
        settings.weatherHurts = !protection.equals("switch");
        body.canBeHurt = !protection.equals("creative");
        body.dead = protection.equals("dead");

        follow(90);

        assertThat(body.struck).isZero();
        assertThat(body.slowed).isZero();
    }

    @Test
    void aTornadoNeverEntersUnloadedGroundAndTheNextOneComesLater() {
        tornado();
        seconds(3);
        body.loaded = false;
        seconds(1);
        body.loaded = true;

        seconds(29);
        assertThat(body.columns).hasSize(3);
        seconds(1);
        assertThat(body.columns).hasSize(4);
    }

    @Test
    void aTornadoEndsAfterItsPath() {
        tornado();
        seconds(121);
        assertThat(body.columns).hasSize(121);

        seconds(5);

        assertThat(body.columns).hasSize(121);
    }

    @Test
    void aTornadoEndsWithItsEvent() {
        tornado();
        Spot start = body.head;
        seconds(20);
        shown = Optional.empty();
        seconds(1);
        tornado();
        body.columns.clear();

        seconds(1);

        assertThat(flat(body.columns.getFirst(), start)).isCloseTo(40, within(0.01));
    }

    @Test
    void aColumnThatCannotBeShownDoesNoHarm() {
        tornado();
        body.canShow = false;

        seconds(120);

        assertThat(body.struck).isZero();
    }

    @Test
    void aColumnThatStopsShowingDoesNoHarm() {
        tornado();
        follow(70);
        double before = body.struck;
        body.canShow = false;

        follow(15);

        assertThat(body.struck).isEqualTo(before);
    }

    @Test
    void aColumnNobodySawForAWhileIsOver() {
        tornado();
        Spot start = body.head;
        seconds(10);
        clock.now = clock.now.plusSeconds(10);
        body.columns.clear();

        seconds(1);

        assertThat(flat(body.columns.getFirst(), start)).isCloseTo(40, within(0.01));
    }

    @Test
    void theColumnMovesOnceASecondHoweverManyPlayersLookOn() {
        tornado();
        FakeBody other = new FakeBody(body.head);
        for (int i = 0; i < 3; i++) {
            clock.now = clock.now.plusSeconds(1);
            turns.forEach(turn -> turn.accept(body));
            turns.forEach(turn -> turn.accept(other));
        }

        assertThat(body.columns).hasSize(3);
        assertThat(other.columns).isEmpty();
    }

    @Test
    void aSlowedWalkerInTheMiddleIsOutOfReachWithinTwelveSecondsInEveryDirection() throws IOException {
        String slow = Files.readString(Path.of("src/main/resources/Server/Entity/Effects/Status/MT_Tornado_Slow.json"));
        Matcher factor =
                Pattern.compile("\"HorizontalSpeedMultiplier\": ([0-9.]+)").matcher(slow);
        assertThat(factor.find()).isTrue();
        // Hytale walks at 1.65 blocks a second.
        double walk = 1.65 * Double.parseDouble(factor.group(1));
        tornado();
        seconds(13);
        Spot first = body.columns.getFirst();

        for (int degrees = 0; degrees < 360; degrees++) {
            double x = Math.cos(Math.toRadians(degrees)) * walk;
            double z = Math.sin(Math.toRadians(degrees)) * walk;
            assertThat(IntStream.rangeClosed(1, 12).anyMatch(after -> {
                        Spot column = body.columns.get(after);
                        return Math.hypot(first.x() + x * after - column.x(), first.z() + z * after - column.z()) > 6;
                    }))
                    .as("walking %s degrees", degrees)
                    .isTrue();
        }
    }

    @Test
    void aYoungColumnHarmsNobodyNotEvenWhoStandsWhereItStarts() {
        tornado();
        FakeBody other = new FakeBody(body.head);
        seconds(70, other);
        other.loaded = false;
        seconds(1, other);
        other.loaded = true;
        seconds(29, other);
        double before = other.struck;
        int slowed = other.slowed;

        // Another player's turn makes the next one, and it starts right on this one.
        for (int i = 0; i < 10; i++) {
            clock.now = clock.now.plusSeconds(1);
            turns.forEach(turn -> turn.accept(body));
            Spot column = body.columns.getLast();
            other.head = new Spot(column.world(), column.x(), other.head.y(), column.z());
            turns.forEach(turn -> turn.accept(other));
        }
        assertThat(other.struck).isEqualTo(before);
        assertThat(other.slowed).isEqualTo(slowed);

        clock.now = clock.now.plusSeconds(1);
        turns.forEach(turn -> turn.accept(body));
        Spot column = body.columns.getLast();
        other.head = new Spot(column.world(), column.x(), other.head.y(), column.z());
        turns.forEach(turn -> turn.accept(other));
        assertThat(other.struck).isGreaterThan(before);
        assertThat(other.slowed).isEqualTo(slowed + 1);
    }

    @Test
    void frostbiteIsNotSlowedFurtherByATornado() {
        tornado();
        body.frozen = true;

        follow(71);

        assertThat(body.struck).isPositive();
        assertThat(body.slowed).isZero();
    }

    @ParameterizedTest
    @CsvSource({"0.25, 0", "0.6, 0.99999", "0.85, 0.75"})
    void aColumnStartsFortyBlocksOffAndPassesWithinEight(double angle, double side) {
        shown = Optional.of(PlanetWeather.TORNADO);
        chance = angle;
        roll = side;
        Spot head = body.head;

        seconds(2);

        Spot first = body.columns.get(0);
        assertThat(first.x()).isCloseTo(head.x() + 40 * Math.cos(angle * 2 * Math.PI), within(0.01));
        assertThat(first.z()).isCloseTo(head.z() + 40 * Math.sin(angle * 2 * Math.PI), within(0.01));
        // How near its straight line comes to where the player stood.
        double aside = Math.abs(side * 2 - 1) * 8;
        double dx = body.columns.get(1).x() - first.x();
        double dz = body.columns.get(1).z() - first.z();
        double near = Math.abs(dx * (head.z() - first.z()) - dz * (head.x() - first.x())) / Math.hypot(dx, dz);
        assertThat(near).isCloseTo(40 * aside / Math.hypot(40, aside), within(0.01));
    }

    @ParameterizedTest
    @CsvSource({"67.9, true", "68.1, false"})
    void aTornadoReachesSevenBlocksUp(double height, boolean hurts) {
        body.terrain = (x, z) -> 60;
        body.head = new Spot("default", 0, height, 0);
        tornado();

        follow(70);

        assertThat(body.struck > 0).isEqualTo(hurts);
    }

    @Test
    void theColumnFollowsTheGroundUpAndDown() {
        body.terrain = (x, z) -> 60 + 5 * Math.sin(x / 3);
        tornado();

        seconds(30);

        assertThat(body.columns)
                .allSatisfy(at -> assertThat(at.y()).isCloseTo(61 + 5 * Math.sin(at.x() / 3), within(0.0001)));
        assertThat(body.columns.stream().mapToDouble(Spot::y).distinct().count())
                .isGreaterThan(10);
    }

    private static double flat(Spot one, Spot other) {
        return Math.hypot(one.x() - other.x(), one.z() - other.z());
    }

    private final List<Spot> struckByMod = new ArrayList<>();
    private Runnable onStrike = () -> {};

    private WeatherKind.Builder hail() {
        return WeatherKind.builder("mymod:hail", "Hail", (world, spot) -> {
            struckByMod.add(spot);
            onStrike.run();
        });
    }

    private Subscription showing(WeatherKind.Builder kind) {
        Subscription added = kinds.add("mymod", 0, kind.build());
        shown = Optional.of("mymod:hail");
        return added;
    }

    @Test
    void aHarmlessKindStrikesAtOnceEvenWithOurSwitchesOff() {
        settings.weatherHurts = false;
        showing(hail());

        seconds(1);

        assertThat(struckByMod).containsExactly(new Spot("default", 0, 68.4, 0));
        assertThat(messenger.textsTo(body.player())).isEmpty();
    }

    @Test
    void aHurtingKindWarnsAndWaitsAMinute() {
        showing(hail().hurtsPlayers());

        seconds(60);
        assertThat(struckByMod).isEmpty();
        assertThat(messenger.textsTo(body.player())).containsExactly("multiversaltale.sky.added.danger");

        seconds(1);
        assertThat(body.shown).contains(LivingBody.Sign.MARK);
        assertThat(struckByMod).isEmpty();
        seconds(3);
        assertThat(struckByMod).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({
        "true, false, false, true",
        "false, true, true, false",
        "true, true, true, false",
        "true, true, false, true"
    })
    void aKindIsOnlyCalledWhileItsSwitchesAreOn(boolean hurts, boolean breaks, boolean hurtOn, boolean breakOn) {
        settings.weatherHurts = hurtOn;
        settings.weatherBreaksBlocks = breakOn;
        WeatherKind.Builder kind = hail();
        if (hurts) {
            kind.hurtsPlayers();
        }
        if (breaks) {
            kind.breaksBlocks();
        }
        showing(kind);

        seconds(90);

        assertThat(struckByMod).isEmpty();
        assertThat(messenger.textsTo(body.player())).isEmpty();
    }

    @Test
    void aBreakingKindIsCalledWithItsSwitchOn() {
        settings.weatherBreaksBlocks = true;
        showing(hail().breaksBlocks());

        seconds(1);

        assertThat(struckByMod).hasSize(1);
    }

    @Test
    void theSwitchesAreReadAgainRightBeforeTheCall() {
        worlds.queued = true;
        settings.weatherBreaksBlocks = true;
        showing(hail().breaksBlocks());
        seconds(1);

        settings.weatherBreaksBlocks = false;
        worlds.run();

        assertThat(struckByMod).isEmpty();
    }

    @Test
    void aKindsOwnSwitchStopsIt() {
        settings.offKinds.add("mymod:hail");
        showing(hail());

        seconds(5);

        assertThat(struckByMod).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true"})
    void aKindThatHurtsOrBreaksNeverStrikesInTheMainWorld(boolean hurts, boolean breaks) {
        worlds.main = "default";
        settings.weatherBreaksBlocks = true;
        WeatherKind.Builder kind = hail();
        if (hurts) {
            kind.hurtsPlayers();
        }
        if (breaks) {
            kind.breaksBlocks();
        }
        showing(kind);

        seconds(90);

        assertThat(struckByMod).isEmpty();
        assertThat(messenger.textsTo(body.player())).isEmpty();
    }

    @Test
    void aHurtingKindStartsTheMinuteAgainAfterATeleport() {
        showing(hail().hurtsPlayers());
        seconds(61);
        struckByMod.clear();

        body.teleported = OptionalLong.of(5);
        seconds(60);

        assertThat(struckByMod).isEmpty();
        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @Test
    void noStrikeIsAimedNearSomebodyStillInsideTheirMinute() {
        showing(hail().hurtsPlayers());
        seconds(61);
        struckByMod.clear();
        FakeBody newcomer = new FakeBody(new Spot("default", 8, 70, 0));

        for (int i = 0; i < 60; i++) {
            clock.now = clock.now.plusSeconds(1);
            draws = 0;
            chance = 1;
            turns.forEach(turn -> turn.accept(newcomer));
            draws = 0;
            chance = 0;
            turns.forEach(turn -> turn.accept(body));
        }

        assertThat(struckByMod).isEmpty();
    }

    @Test
    void theDeadAndTheProtectedAreNotAimedAt() {
        showing(hail().hurtsPlayers());
        body.canBeHurt = false;

        seconds(90);

        assertThat(struckByMod).isEmpty();
    }

    @Test
    void aKindThatThrowsFiveTimesInARowIsSwitchedOffAlone() {
        onStrike = () -> {
            throw new AssertionError("broken");
        };
        showing(hail());

        seconds(9);

        assertThat(struckByMod).hasSize(5);
        assertThat(kinds.off("mymod:hail")).isTrue();
        assertThat(kinds.find("mymod:hail")).isPresent();
    }

    @Test
    void aSlowKindIsSwitchedOffAndAFastCallInBetweenStartsTheCountAgain() {
        long[] take = {11_000_000};
        onStrike = () -> nanos += take[0];
        showing(hail());

        seconds(4);
        take[0] = 10_000_000;
        seconds(1);
        take[0] = 11_000_000;
        seconds(4);
        assertThat(kinds.off("mymod:hail")).isFalse();
        seconds(3);

        assertThat(struckByMod).hasSize(10);
    }

    @Test
    void theKindOfAnUnloadedModGoesAway() {
        showing(hail());
        modRuns = false;

        scheduler.runAll();

        assertThat(kinds.find("mymod:hail")).isEmpty();
    }

    @Test
    void aStrikeOfAKindAndOfOursIsPublishedByTheSweep() {
        List<WeatherStruck> published = new ArrayList<>();
        events.subscribe(WeatherStruck.class, published::add);
        showing(hail());
        seconds(1);
        assertThat(published).isEmpty();
        scheduler.runAll();
        assertThat(published).extracting(WeatherStruck::kind).containsExactly("mymod:hail");

        published.clear();
        shown = Optional.of(PlanetWeather.STORM);
        seconds(65);
        scheduler.runAll();

        assertThat(published).isNotEmpty().allMatch(one -> one.kind().equals(PlanetWeather.STORM));
    }

    @ParameterizedTest
    @CsvSource({"other:hail, mymod", "multiversaltale:hail, multiversaltale", "mymod:Hail, mymod", "mymod, mymod"})
    void aModCanOnlyAddKindsUnderItsOwnId(String id, String modId) {
        assertThatThrownBy(() -> kinds.add(
                        modId,
                        0,
                        WeatherKind.builder(id, "x", (world, spot) -> {}).build()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aModReadsAndRemovesItsOwnKinds() {
        Subscription added = showing(hail());
        assertThat(kinds.of("mymod")).extracting(WeatherKind::id).containsExactly("mymod:hail");
        assertThat(kinds.of("other")).isEmpty();

        added.close();

        assertThat(kinds.of("mymod")).isEmpty();
        assertThat(kinds.find("mymod:hail")).isEmpty();
    }

    /** A tornado old enough to take leaves. */
    private void stripping() {
        settings.weatherBreaksBlocks = true;
        standing = "Plant_Leaves_Oak";
        tornado();
        seconds(10);
        assertThat(broken).isEmpty();
    }

    @Test
    void leavesAreTakenAtMostOnceASecondWithPlayersAThirdOfASecondApart() {
        stripping();
        int[] heights = {0};
        body.terrain = (x, z) -> {
            heights[0]++;
            return body.head.y() - 2.6;
        };
        List<FakeBody> players = List.of(body, new FakeBody(body.head), new FakeBody(body.head));
        players.forEach(player -> player.terrain = body.terrain);

        for (int i = 0; i < 90; i++) {
            clock.now = clock.now.plusMillis(i % 3 == 2 ? 334 : 333);
            FakeBody player = players.get(i % 3);
            draws = 0;
            turns.forEach(turn -> turn.accept(player));
        }

        List<Instant> times = brokenAt.stream().distinct().toList();
        assertThat(times).hasSizeBetween(20, 30);
        for (int i = 1; i < times.size(); i++) {
            assertThat(Duration.between(times.get(i - 1), times.get(i))).isGreaterThanOrEqualTo(Duration.ofSeconds(1));
        }
        assertThat(broken).hasSize(times.size() * 4);
        // Per second: the column's ground, two marks ahead and at most eight spots.
        assertThat(heights[0]).isLessThanOrEqualTo(31 * 11);
        assertThat(players.stream().mapToInt(player -> player.columns.size()).sum())
                .isLessThanOrEqualTo(43);
    }

    @Test
    void onlyOneHandOverWaitsForAWorld() {
        stripping();
        worlds.queued = true;

        seconds(5);
        assertThat(worlds.waiting()).isOne();
        worlds.run();

        assertThat(broken).hasSize(4);
        seconds(1);
        assertThat(worlds.waiting()).isOne();
    }

    @Test
    void aHandOverAClosedWorldDroppedDoesNotWaitForEver() {
        stripping();
        worlds.queued = true;
        seconds(1);
        worlds.drop();
        worlds.openings.put("default", 2L);

        seconds(1);

        assertThat(worlds.waiting()).isOne();
    }

    @ParameterizedTest
    @CsvSource({"switch", "stopped", "ended", "reopened", "next column", "run out"})
    void leavesHandedOverAreNotTakenOnceThatIsNoLongerWanted(String why) {
        stripping();
        worlds.queued = true;
        seconds(1);
        switch (why) {
            case "switch" -> settings.weatherBreaksBlocks = false;
            case "stopped" -> module.shutdown();
            case "ended" -> shown = Optional.empty();
            case "reopened" -> worlds.openings.put("default", 2L);
            case "run out" -> {
                // It reaches unloaded ground, and the next one of this world starts later.
                body.loaded = false;
                seconds(1);
                body.loaded = true;
                clock.now = clock.now.plusSeconds(40);
                turns.forEach(turn -> turn.accept(body));
            }
            default -> {
                // Nobody sees it for a while, so another one starts.
                clock.now = clock.now.plusSeconds(10);
                turns.forEach(turn -> turn.accept(body));
            }
        }

        worlds.run();

        assertThat(broken).isEmpty();
    }

    @Test
    void aStrikeOfAnotherModRunsAfterTheTickAndNotInsideIt() {
        List<Boolean> inside = new ArrayList<>();
        onStrike = () -> inside.add(worlds.inTick);
        showing(hail());

        seconds(1);

        assertThat(inside).containsExactly(false);
    }

    @Test
    void aKindThatFailsNowAndThenIsLoggedWithoutFloodingAndStays() {
        int[] calls = {0};
        onStrike = () -> {
            if (calls[0]++ % 2 == 0) {
                throw new AssertionError("broken");
            }
        };
        showing(hail());

        seconds(20);

        assertThat(struckByMod).hasSize(20);
        assertThat(kinds.off("mymod:hail")).isFalse();
        assertThat(kindLog.lines)
                .filteredOn(line -> line.contains("mymod:hail"))
                .hasSize(1);
    }

    @Test
    void aKindOfAModUnloadedInTheMiddleOfItsStormDoesNothingMore() {
        showing(hail().hurtsPlayers());
        seconds(70);
        worlds.queued = true;
        seconds(1);
        int before = struckByMod.size();
        assertThat(before).isPositive();
        messenger.sent.clear();

        modRuns = false;
        scheduler.runAll();
        worlds.run();
        worlds.queued = false;
        seconds(70);

        assertThat(struckByMod).hasSize(before);
        assertThat(messenger.textsTo(body.player())).isEmpty();
    }

    @Test
    void aStrikeStillWaitingWhenOtherWeatherComesIsDropped() {
        showing(hail());
        worlds.queued = true;
        seconds(1);

        shown = Optional.of(PlanetWeather.STORM);
        worlds.run();

        assertThat(struckByMod).isEmpty();
    }

    @Test
    void aHandOverThatNeverRunsIsGivenUpAfterFiveSecondsAndTheOldOneDoesNothing() {
        stripping();
        worlds.queued = true;
        seconds(1);
        seconds(4);
        assertThat(worlds.waiting()).isOne();

        seconds(1);
        assertThat(worlds.waiting()).isEqualTo(2);
        worlds.run();

        assertThat(broken).hasSize(4);
    }

    @Test
    void aHandOverTheWorldDoesNotTakeOnIsTriedAgainAtTheNextStep() {
        stripping();
        worlds.refuses = true;
        seconds(1);
        worlds.refuses = false;

        seconds(1);

        assertThat(broken).hasSize(4);
    }

    @Test
    void aLateTaskAndAPromptOneDoNotTakeEightAtOnce() {
        stripping();
        worlds.queued = true;
        // The column goes on while its task waits.
        seconds(4);
        worlds.run();
        worlds.queued = false;
        assertThat(broken).hasSize(4);

        clock.now = clock.now.plusMillis(950);
        turns.forEach(turn -> turn.accept(body));

        assertThat(broken).hasSize(4);
        seconds(1);
        assertThat(broken).hasSize(8);
    }

    @Test
    void afterAChangeInTheWrongPlaceATornadoHandsNothingOverAgain() {
        stripping();
        settings.weatherBreaksBlocks = true;
        wrongThread = true;
        seconds(1);
        worlds.queued = true;

        seconds(10);

        assertThat(worlds.waiting()).isZero();
    }

    @Test
    void aHurtingStrikeNeverComesWhereItsMarkCouldNotBeShown() {
        showing(hail().hurtsPlayers());
        body.canShow = false;

        seconds(90);

        assertThat(struckByMod).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"ended", "again", "reopened", "restarted", "switch", "unloaded", "main", "off", "breaks", "kind", "away"
    })
    void aMarkedStrikeOfAnotherModDoesNotOutliveWhatItWasMarkedUnder(String why) {
        if (why.equals("off")) {
            onStrike = () -> {
                throw new AssertionError("broken");
            };
        }
        settings.weatherBreaksBlocks = true;
        showing(why.equals("breaks") ? hail().hurtsPlayers().breaksBlocks() : hail().hurtsPlayers());
        seconds(61);
        chance = 1;
        assertThat(scheduler.entries)
                .filteredOn(one -> one.period == null && !one.cancelled)
                .hasSize(1);
        switch (why) {
            case "ended" -> shown = Optional.empty();
            case "reopened" -> worlds.openings.put("default", 2L);
            case "restarted" -> {
                module.shutdown();
                module.start(context);
                // Before anybody has had a turn again, which would block it for another reason.
                later();
                clock.now = clock.now.plusSeconds(4);
                later();
            }
            case "switch" -> settings.weatherHurts = false;
            case "breaks" -> settings.weatherBreaksBlocks = false;
            case "kind" -> settings.offKinds.add("mymod:hail");
            case "again" -> started = 2;
            case "away" -> move(500, 0);
            case "main" -> worlds.main = "default";
            case "off" -> {
                WeatherKind kind = kinds.find("mymod:hail").orElseThrow();
                for (int i = 0; i < 5; i++) {
                    kinds.call(kind, () -> kind.strike().strike("default", body.head));
                }
                struckByMod.clear();
            }
            default -> {
                modRuns = false;
                scheduler.entries.stream()
                        .filter(one -> one.period != null && !one.cancelled)
                        .forEach(one -> one.work.run());
            }
        }

        seconds(5);

        assertThat(struckByMod).isEmpty();
    }

    private void sweep() {
        scheduler.entries.stream()
                .filter(one -> one.period != null && !one.cancelled)
                .forEach(one -> one.work.run());
    }

    @Test
    void aStrikeMarkedBeforeSomebodyDiedAndRoseBetweenTwoTurnsDoesNotCome() {
        showing(hail().hurtsPlayers());
        worlds.players.put("default", List.of(body.player()));
        seconds(61);
        struckByMod.clear();
        chance = 0;
        clock.now = clock.now.plusSeconds(1);
        draws = 0;
        turns.forEach(turn -> turn.accept(body));
        later();
        assertThat(scheduler.entries).anyMatch(one -> one.period == null && !one.cancelled);

        revived.accept(body.player());
        clock.now = clock.now.plusSeconds(3);
        later();

        assertThat(struckByMod).isEmpty();
    }

    @Test
    void theDeadHoldAStrikeBackLikeSomebodyNotLookedAt() {
        showing(hail().hurtsPlayers());
        worlds.players.put("default", List.of(body.player()));
        seconds(65);
        struckByMod.clear();
        body.dead = true;

        seconds(5);

        assertThat(struckByMod).isEmpty();
    }

    @Test
    void somebodyListedWhoLeftTheWorldStartsTheTenSecondsAgain() {
        showing(hail().hurtsPlayers());
        seconds(65);
        FakeBody ghost = new FakeBody(body.head);
        worlds.players.put("default", List.of(body.player(), ghost.player()));
        seconds(20);
        worlds.players.put("default", List.of(body.player()));
        seconds(1);
        sweep();
        worlds.players.put("default", List.of(body.player(), ghost.player()));
        seconds(3);
        struckByMod.clear();

        seconds(4);

        assertThat(struckByMod).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"turn", "connection"})
    void somebodyWithoutATurnHoldsHurtingStrikesBackForTenSecondsOnly(String again) {
        showing(hail().hurtsPlayers());
        seconds(65);
        FakeBody ghost = new FakeBody(body.head);
        ghost.canBeHurt = false;
        worlds.players.put("default", List.of(body.player(), ghost.player()));
        seconds(1);
        struckByMod.clear();

        seconds(8);
        assertThat(struckByMod).isEmpty();
        seconds(6);
        assertThat(struckByMod).isNotEmpty();

        if (again.equals("turn")) {
            seconds(1, ghost);
            seconds(4);
        } else {
            events.publish(new PlayerJoined(new PlayerInfo(ghost.player(), "Bo")));
        }
        seconds(3);
        struckByMod.clear();
        seconds(4);
        assertThat(struckByMod).isEmpty();
        seconds(12);
        assertThat(struckByMod).isNotEmpty();
    }

    @Test
    void theDeadCountAsNotLookedAtForTenSeconds() {
        showing(hail().hurtsPlayers());
        FakeBody other = new FakeBody(body.head);
        worlds.players.put("default", List.of(body.player(), other.player()));
        for (int i = 0; i < 65; i++) {
            seconds(1, other);
            clock.now = clock.now.minusSeconds(1);
            seconds(1);
        }
        other.dead = true;
        struckByMod.clear();

        for (int i = 0; i < 8; i++) {
            seconds(1, other);
            clock.now = clock.now.minusSeconds(1);
            seconds(1);
        }
        assertThat(struckByMod).isEmpty();

        for (int i = 0; i < 12; i++) {
            seconds(1, other);
            clock.now = clock.now.minusSeconds(1);
            seconds(1);
        }
        assertThat(struckByMod).isNotEmpty();
    }

    @ParameterizedTest
    @CsvSource({"elsewhere", "long ago"})
    void aLookElsewhereOrLongAgoDoesNotCount(String look) {
        showing(hail().hurtsPlayers());
        seconds(65);
        FakeBody other =
                new FakeBody(look.equals("elsewhere") ? new Spot("Home", 0, 70, 0) : new Spot("default", 500, 70, 500));
        other.canBeHurt = false;
        seconds(1, other);
        if (look.equals("long ago")) {
            seconds(30);
        }
        worlds.players.put("default", List.of(body.player(), other.player()));
        struckByMod.clear();

        seconds(6);

        assertThat(struckByMod).isEmpty();
    }

    @Test
    void ofTwoWithTheSamePriorityTheFirstStays() {
        WeatherKind first = hail().build();
        kinds.add("mymod", 0, first);
        kinds.add("mymod", 0, hail().build());

        assertThat(kinds.find("mymod:hail")).containsSame(first);
        assertThat(kinds.of("mymod")).containsExactly(first);
    }

    @Test
    void whatTheSweepPublishesFromATimerReachesListenersOnTheNewsThread() throws Exception {
        Turn timer = new Turn();
        events.handOffWhen(timer::held);
        CompletableFuture<Thread> told = new CompletableFuture<>();
        events.subscribe(WeatherStruck.class, event -> told.complete(Thread.currentThread()));
        showing(hail());
        seconds(1);

        timer.run(this::sweep);

        assertThat(told.get(5, TimeUnit.SECONDS)).isNotSameAs(Thread.currentThread());
        events.clear();
    }

    @Test
    void theSweepNeverThrowsAsARepeatingTaskThatThrowsIsNotRunAgain() {
        seconds(1);
        clock.now = null;

        scheduler.entries.stream()
                .filter(one -> one.period != null && !one.cancelled)
                .forEach(one -> assertThatCode(one.work::run).doesNotThrowAnyException());
    }

    @Test
    void somebodyLookedAtButNeverAimedAtDoesNotStopTheStrikes() {
        showing(hail().hurtsPlayers());
        FakeBody creative = new FakeBody(body.head);
        creative.canBeHurt = false;
        worlds.players.put("default", List.of(body.player(), creative.player()));

        for (int i = 0; i < 70; i++) {
            seconds(1, creative);
            clock.now = clock.now.minusSeconds(1);
            seconds(1);
        }

        assertThat(struckByMod).isNotEmpty();
    }

    @ParameterizedTest
    @CsvSource({"true", "false"})
    void theHigherPriorityWinsInEitherOrder(boolean higherFirst) {
        WeatherKind low = hail().build();
        WeatherKind high = hail().build();
        kinds.add("mymod", higherFirst ? 1 : 0, higherFirst ? high : low);
        kinds.add("mymod", higherFirst ? 0 : 1, higherFirst ? low : high);

        assertThat(kinds.find("mymod:hail")).containsSame(high);
        assertThat(kindLog.lines).anyMatch(line -> line.contains("mymod:hail was added more than once"));
    }

    @Test
    void theNextRegistrationStartsAfreshWhenASwitchedOffOneLeaves() {
        onStrike = () -> {
            throw new AssertionError("broken");
        };
        Subscription first = showing(hail());
        List<Spot> next = new ArrayList<>();
        kinds.add(
                "mymod",
                0,
                WeatherKind.builder("mymod:hail", "Hail", (world, spot) -> next.add(spot))
                        .build());
        seconds(6);
        assertThat(kinds.off("mymod:hail")).isTrue();

        first.close();
        first.close();
        seconds(1);

        assertThat(kinds.off("mymod:hail")).isFalse();
        assertThat(next).hasSize(1);
    }

    @Test
    void anOldSubscriptionDoesNotTakeOutANewerAdd() {
        WeatherKind kind = hail().build();
        Subscription old = kinds.add("mymod", 0, kind);
        old.close();
        kinds.add("mymod", 0, kind);

        old.close();

        assertThat(kinds.find("mymod:hail")).isPresent();
    }

    @Test
    void aKindThatGoesOnFailingIsLoggedAgainAfterAMinute() {
        int[] calls = {0};
        onStrike = () -> {
            if (calls[0]++ % 2 == 0) {
                throw new AssertionError("broken");
            }
        };
        showing(hail());
        seconds(10);

        nanos += Duration.ofMinutes(1).toNanos();
        seconds(10);

        assertThat(kindLog.lines)
                .filteredOn(line -> line.contains("mymod:hail"))
                .hasSize(2);
    }

    @Test
    void aPruneThatKeepsThrowingStillTellsTheStrikesAndDoesNotFloodTheLog() {
        List<WeatherStruck> published = new ArrayList<>();
        events.subscribe(WeatherStruck.class, published::add);
        showing(hail());
        seconds(1);
        pruneFails = true;

        scheduler.runAll();
        scheduler.runAll();

        assertThat(published).hasSize(1);
        assertThat(moduleLog.lines).hasSize(1);
    }

    @Test
    void strikesNobodyHasBeenToldOfYetAreLimited() {
        List<WeatherStruck> published = new ArrayList<>();
        events.subscribe(WeatherStruck.class, published::add);
        showing(hail());
        seconds(1100);

        scheduler.runAll();

        assertThat(published).hasSize(1000);
    }

    @Test
    void badInputIsRefusedByName() {
        WeatherKind kind =
                WeatherKind.builder("null:hail", "x", (world, spot) -> {}).build();
        assertThatThrownBy(() -> kinds.add(null, 0, kind))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("modId");
        assertThatThrownBy(() -> kinds.add(" ", 0, kind)).hasMessageContaining("modId");
        assertThatThrownBy(() -> kinds.add("mymod", 0, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("kind");
        assertThatThrownBy(() ->
                        WeatherKind.builder(null, "x", (world, spot) -> {}).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id");
        assertThatThrownBy(() -> hail().weather(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("weather");
    }
}
