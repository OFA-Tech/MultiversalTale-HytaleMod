package net.ofatech.multiversaltale.application.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.ofatech.multiversaltale.api.GhostsApi.Revived;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.api.RealmsApi.Entered;
import net.ofatech.multiversaltale.application.sky.StormModule;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.SuitKind;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.multiversaltale.domain.ports.command.ArgSpec;
import net.ofatech.multiversaltale.domain.result.ErrorType;
import net.ofatech.multiversaltale.fakes.FakeMenuPage;
import net.ofatech.multiversaltale.fakes.FakePlatform;
import net.ofatech.multiversaltale.fakes.TestComponents;
import net.ofatech.multiversaltale.fakes.TestModPlatforms;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/** Builds every discovered component against fake ports: the "does it all resolve" test. */
class ModRuntimeTest {

    private final FakePlatform platform = new FakePlatform();
    private final ModRuntime runtime = new ModRuntime(platform, ModRuntimeTest.class.getClassLoader());

    @AfterEach
    void shutDown() {
        runtime.shutdown();
    }

    @Test
    void setupResolvesAndRegistersEveryComponent() {
        runtime.setup();

        assertThat(platform.commands.commands).containsKey("test-wave");
        assertThat(platform.connectedPublisher).isNotNull();
        assertThat(platform.log.contains("Set up on Fake")).isTrue();
    }

    @Test
    void gameEventsReachDiscoveredHandlers() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");

        platform.connectedPublisher.publish(new PlayerJoined(alice));

        assertThat(platform.messenger.textsTo(alice.id())).containsExactly("No motto");
    }

    @Test
    void anEventFromATimerIsToldOnAnotherThread() throws Exception {
        runtime.setup();
        CountDownLatch told = new CountDownLatch(1);
        List<Thread> on = new ArrayList<>();
        MultiversalTaleApi.find().orElseThrow().events().subscribe(PlayerJoined.class, event -> {
            on.add(Thread.currentThread());
            told.countDown();
        });
        platform.scheduler.inTurn = true;

        platform.connectedPublisher.publish(new PlayerJoined(platform.players.join("Alice")));

        assertThat(told.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(on).doesNotContain(Thread.currentThread());
    }

    @Test
    void commandsRunThroughTheirSpec() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");

        var ok = platform.commands.run("test-wave", alice, Map.of("player", "Bob"));
        var empty = platform.commands.run("test-wave", alice, Map.of("player", " "));

        assertThat(ok.value().text()).contains("You waved at Bob.");
        assertThat(empty.error().type()).isEqualTo(ErrorType.VALIDATION);
        assertThat(platform.commands.commands.get("test-wave").spec().permission())
                .contains("wave");
    }

    /** Every command and each of its forms must say which screen does the same. */
    @Test
    void everyRegisteredCommandHasAScreen() throws IOException {
        runtime.setup();
        List<String> registered = new ArrayList<>();
        platform.commands.commands.forEach((name, command) -> {
            if (name.startsWith("test-")) {
                return;
            }
            registered.add("/" + name);
            // A second argument would be a way to use the command that this test cannot see.
            String forms = command.spec().args().getFirst().description();
            for (ArgSpec arg : command.spec().args().stream().skip(1).toList()) {
                assertThat(forms).contains("--" + arg.name() + "=");
            }
            for (String form : forms.split(", ")) {
                registered.add("/" + name + " " + form);
            }
        });

        List<String> listed = Files.readAllLines(Path.of("docs/screens.md")).stream()
                .filter(line -> line.startsWith("| `/"))
                .map(line -> line.substring(3, line.indexOf('`', 3)).replace("\\|", "|"))
                .toList();

        assertThat(listed).containsExactlyInAnyOrderElementsOf(registered);
    }

    @Test
    void theScreensAreInTheHubWhileTheModRuns() {
        platform.mods.loaded.add(TestModPlatforms.SETTINGS);
        runtime.setup();
        runtime.start();
        FakeMenuPage page = TestModPlatforms.Settings.menuPage;
        assertThat(page.menu).isNotNull();

        runtime.shutdown();

        assertThat(page.menu).isNull();
    }

    @Test
    void apiIsAvailableOnlyBetweenSetupAndShutdown() {
        assertThat(MultiversalTaleApi.find()).isEmpty();
        assertThatThrownBy(MultiversalTaleApi::get).isInstanceOf(IllegalStateException.class);

        runtime.setup();
        assertThat(MultiversalTaleApi.find()).contains(MultiversalTaleApi.get());
        assertThat(MultiversalTaleApi.get().apiVersion()).isEqualTo(MultiversalTaleApi.VERSION);

        runtime.shutdown();
        assertThat(MultiversalTaleApi.find()).isEmpty();
    }

    @Test
    void otherModsReceiveEventsThroughTheApi() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");
        List<PlayerJoined> heard = new ArrayList<>();
        MultiversalTaleApi.get().events().subscribe(PlayerJoined.class, heard::add);

        platform.connectedPublisher.publish(new PlayerJoined(alice));

        assertThat(heard).containsExactly(new PlayerJoined(alice));
    }

    @Test
    void otherModsReachTheDangersThroughTheApi() {
        runtime.setup();
        // An id that looks like ours is refused, even by another mod.
        assertThatThrownBy(() -> MultiversalTaleApi.get()
                        .dangers()
                        .register(
                                "mymod",
                                0,
                                new Danger(
                                        "multiversaltale:toxin",
                                        "Toxin",
                                        60,
                                        0.1,
                                        10,
                                        Optional.empty(),
                                        Optional.empty(),
                                        false,
                                        false,
                                        new Danger.Texts("first", Optional.empty(), "harm", Optional.of("death")))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("are ours");
    }

    @Test
    void otherModsReachTheGhostsThroughTheApi() {
        runtime.setup();
        runtime.start();
        // A player who never joined is not online, so reviving them is refused.
        assertThat(MultiversalTaleApi.get()
                        .ghosts()
                        .revive(PlayerId.of(UUID.randomUUID()))
                        .join())
                .isEqualTo(Revived.NOT_ONLINE);
    }

    @Test
    void otherModsReachTheRealmsThroughTheApi() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");
        assertThat(MultiversalTaleApi.get().realms().enter(alice.id(), "no_such_realm"))
                .isEqualTo(Entered.UNKNOWN);
    }

    @Test
    void otherModsReachTheZonesThroughTheApi() {
        runtime.setup();
        assertThatThrownBy(() -> MultiversalTaleApi.get()
                        .zones()
                        .register(
                                "mymod",
                                0,
                                "{\"id\":\"mymod:z\",\"place\":\"multiversaltale:earth\","
                                        + "\"area\":{\"from\":[0,0,0],\"to\":[10,10,10]}}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("danger");
    }

    @Test
    void otherModsReachTheSuitsThroughTheApi() {
        runtime.setup();
        // Our basic suit item is refused and the refusal is logged, not thrown.
        Subscription handle = MultiversalTaleApi.get()
                .suits()
                .register("mymod", 0, new SuitKind("MT_Space_Suit", SuitKind.Slot.CHEST, Map.of(), 0, false));
        assertThat(handle).isNotNull();
        assertThat(platform.log.lines).anyMatch(line -> line.contains("MT_Space_Suit is ours"));
    }

    @Test
    void otherModsReachThePlacesThroughTheApi() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");

        assertThat(MultiversalTaleApi.get().places().list()).isEmpty();
        assertThat(MultiversalTaleApi.get()
                        .places()
                        .travel(alice.id(), "test:nowhere")
                        .join())
                .isEqualTo(TripEnd.UNKNOWN_PLACE);
        assertThat(MultiversalTaleApi.get().places().goBack(alice.id()).join()).isEqualTo(TripEnd.NOT_AWAY);
        assertThat(MultiversalTaleApi.get().places().reload(alice.id()).isSuccess())
                .isTrue();
    }

    @Test
    void otherModsReachTheSkyThroughTheApi() {
        runtime.setup();

        assertThat(MultiversalTaleApi.get().sky().season("default")).isEmpty();
    }

    @Test
    void otherModsReachTheRoomsThroughTheApi() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");
        Spot nowhere = new Spot("default", 0, 0, 0);

        assertThat(MultiversalTaleApi.get().rooms().at(nowhere)).isEqualTo(RoomAir.NONE);
        assertThat(MultiversalTaleApi.get()
                        .rooms()
                        .switchMachine(alice.id(), nowhere, true)
                        .error()
                        .code())
                .isEqualTo("Room.NoMachine");
    }

    @Test
    void theStormTurnAndTheCropRuleReallyStart() {
        platform.mods.loaded.add(TestModPlatforms.SETTINGS);
        runtime.setup();

        runtime.start();

        assertThat(platform.turns)
                .extracting(turn -> turn.getClass().getName())
                .anyMatch(name -> name.startsWith(StormModule.class.getName() + "$$"));
        assertThat(platform.crops.followed).isPresent();
        assertThat(TestModPlatforms.Settings.tables.seasons().all()).isNotEmpty();

        runtime.shutdown();
        assertThat(platform.crops.released).isTrue();
    }

    @Test
    void modPlatformsBindWhenTheirModIsLoadedAndFailuresStayIsolated() {
        platform.mods.loaded.add(TestModPlatforms.WORKING);
        platform.mods.loaded.add(TestModPlatforms.BROKEN);
        runtime.setup();

        runtime.start();
        PlayerInfo alice = platform.players.join("Alice");
        platform.connectedPublisher.publish(new PlayerJoined(alice));

        assertThat(platform.messenger.textsTo(alice.id())).containsExactly("Mind the gap");
        assertThat(platform.log.contains("Integration with Test:Broken failed")).isTrue();
    }

    @Test
    void modPlatformsStayInactiveWithoutTheirMod() {
        runtime.setup();
        runtime.start();

        assertThat(platform.log.contains("Test:Working is not installed")).isTrue();
        assertThat(platform.log.contains("Test:Broken is not installed")).isTrue();
        assertThat(platform.log.contains("Integrat")).isFalse();
    }

    @Test
    void tasksAreScheduledAndRunOnceMoreAtShutdown() {
        runtime.setup();
        runtime.start();

        // The save of player data, of drift and meters, and the look at sunrises and changed places.
        assertThat(platform.scheduler.entries).hasSize(3);
        platform.scheduler.runAll();
        assertThat(platform.playerData.flushes).isEqualTo(1);

        runtime.shutdown();
        assertThat(platform.scheduler.entries).allMatch(entry -> entry.cancelled);
        assertThat(platform.playerData.flushes).isEqualTo(2);
    }

    @ParameterizedTest
    @MethodSource("errors")
    void anErrorInOneShutdownDoesNotSkipTheRest(Error error) {
        startedWithAReleaseThatThrows(error);

        runtime.shutdown();

        assertThat(TestModPlatforms.releasedAfter).isTrue();
    }

    static List<Error> errors() {
        return List.of(
                new NoClassDefFoundError(),
                new StackOverflowError(),
                new AssertionError(),
                new ServiceConfigurationError("test"),
                new UnknownError());
    }

    @Test
    void startingAgainDoesNothingButSaySo() {
        runtime.setup();
        runtime.start();
        int scheduled = platform.scheduler.entries.size();

        runtime.start();

        assertThat(platform.scheduler.entries).hasSize(scheduled);
        assertThat(platform.log.lines)
                .filteredOn(line -> line.contains("Already started"))
                .hasSize(1);
    }

    @Test
    void runningOutOfMemoryIsPassedOnAfterTheRestWasCleanedUp() {
        OutOfMemoryError error = new OutOfMemoryError("test");
        startedWithAReleaseThatThrows(error);

        assertThatThrownBy(runtime::shutdown).isSameAs(error);

        assertThat(TestModPlatforms.releasedAfter).isTrue();
    }

    private void startedWithAReleaseThatThrows(Error error) {
        TestModPlatforms.releasing = () -> {
            TestModPlatforms.releasing = () -> {};
            throw error;
        };
        platform.mods.loaded.add(TestModPlatforms.WORKING);
        runtime.setup();
        runtime.start();
    }

    @Test
    void aCancelThatThrowsSkipsNothing() {
        platform.mods.loaded.add(TestModPlatforms.WORKING);
        platform.mods.loaded.add(TestModPlatforms.SETTINGS);
        runtime.setup();
        runtime.start();
        // The first cancel of a shutdown is one of the runtime's own; one inside a module's shutdown follows.
        platform.scheduler.cancelThrows = new AssertionError("cancel");

        runtime.shutdown();

        assertThat(platform.scheduler.entries).allMatch(entry -> entry.cancelled);
        assertThat(platform.playerData.flushes).isEqualTo(1);
    }

    @Test
    void anotherThreadsTaskRunningOutOfMemoryDuringShutdownIsNotTheShutdownsError() {
        List<Throwable> there = new ArrayList<>();
        platform.mods.loaded.add(TestModPlatforms.WORKING);
        runtime.setup();
        runtime.start();
        var task = platform.scheduler.entries.stream()
                .filter(entry -> java.time.Duration.ofMinutes(5).equals(entry.period))
                .findFirst()
                .orElseThrow();
        TestModPlatforms.releasing = () -> {
            TestModPlatforms.releasing = () -> {};
            platform.playerData.flushThrows = new OutOfMemoryError("elsewhere");
            Thread other = new Thread(task.work);
            other.setUncaughtExceptionHandler((thread, e) -> there.add(e));
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            platform.playerData.flushThrows = null;
        };

        runtime.shutdown();

        assertThat(there).hasSize(1);
    }

    @Test
    void runningOutOfMemoryWhileRunningIsLeftToTheScheduler() {
        runtime.setup();
        runtime.start();
        OutOfMemoryError error = new OutOfMemoryError("test");
        platform.playerData.flushThrows = error;

        // The fake runs the bare task; the real scheduler logs it there and keeps the task.
        assertThatThrownBy(platform.scheduler::runAll).isSameAs(error);
        platform.playerData.flushThrows = null;
    }

    @Test
    void aModuleWhoseNameThrowsIsStillStartedAndShutDown() {
        TestComponents.OddModule.enabled = true;
        try {
            runtime.setup();
            TestComponents.OddModule.nameThrows = new AssertionError("name");

            runtime.start();
            assertThat(TestComponents.OddModule.started).isTrue();
            runtime.shutdown();

            assertThat(TestComponents.OddModule.started).isFalse();
        } finally {
            TestComponents.OddModule.enabled = false;
            TestComponents.OddModule.nameThrows = null;
        }
    }

    @Test
    void aSecondBrokenMachineDoesNotReplaceTheFirst() {
        OutOfMemoryError first = new OutOfMemoryError("first");
        InternalError second = new InternalError("second");
        startedWithAReleaseThatThrows(second);
        platform.scheduler.cancelThrows = first;

        assertThatThrownBy(runtime::shutdown).isSameAs(first);
        assertThat(first.getSuppressed()).containsExactly(second);
    }

    @Test
    void aSecondStartWhileTheFirstIsStillAtItDoesNothing() throws InterruptedException {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        TestComponents.OddModule.enabled = true;
        TestComponents.OddModule.starting = () -> {
            inside.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        try {
            runtime.setup();
            Thread first = new Thread(runtime::start);
            first.start();
            assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
            TestComponents.OddModule.starting = () -> {
                throw new AssertionError("started twice");
            };

            Thread second = new Thread(runtime::start);
            second.start();
            second.join(10_000);
            boolean returned = !second.isAlive();
            release.countDown();
            first.join(10_000);

            assertThat(returned).isTrue();
            assertThat(platform.log.lines)
                    .filteredOn(line -> line.contains("Already started"))
                    .hasSize(1);
            assertThat(platform.log.lines).noneMatch(line -> line.contains("Failed to start"));
        } finally {
            release.countDown();
            TestComponents.OddModule.enabled = false;
            TestComponents.OddModule.starting = () -> {};
        }
    }

    @Test
    void aStartThatFailedIsNotTriedAgainAndTheLogSaysSo() {
        TestComponents.OddModule.enabled = true;
        TestComponents.OddModule.starting = () -> {
            throw new OutOfMemoryError("test");
        };
        try {
            runtime.setup();
            assertThatThrownBy(runtime::start).isInstanceOf(OutOfMemoryError.class);
            TestComponents.OddModule.starting = () -> {};

            runtime.start();

            assertThat(TestComponents.OddModule.started).isFalse();
            assertThat(platform.log.lines).anyMatch(line -> line.contains("is not tried again"));
        } finally {
            TestComponents.OddModule.enabled = false;
            TestComponents.OddModule.starting = () -> {};
        }
    }

    @ParameterizedTest
    @CsvSource({"id", "bind"})
    void aModPlatformThatCannotBeBoundDoesNotKeepTheModulesFromStarting(String where) {
        TestComponents.OddModule.enabled = true;
        TestModPlatforms.oddThrowsIn = where;
        platform.mods.loaded.add(TestModPlatforms.ODD);
        try {
            runtime.setup();

            runtime.start();

            assertThat(TestComponents.OddModule.started).isTrue();
        } finally {
            TestComponents.OddModule.enabled = false;
            TestModPlatforms.oddThrowsIn = "";
        }
    }

    @Test
    void modulesStartInTheOrderOfTheirClassNames() {
        TestComponents.order = new java.util.ArrayList<>();
        try {
            runtime.setup();
            runtime.start();

            assertThat(TestComponents.order).containsExactly("start First", "start Second");
        } finally {
            TestComponents.order = null;
        }
    }

    @Test
    void modulesStopInTheReverseOfTheirStartOrder() {
        TestComponents.order = new java.util.ArrayList<>();
        try {
            runtime.setup();
            runtime.start();
            var starts = java.util.List.copyOf(TestComponents.order);
            TestComponents.order.clear();

            runtime.shutdown();

            assertThat(starts).hasSize(2);
            assertThat(TestComponents.order)
                    .containsExactlyElementsOf(starts.reversed().stream()
                            .map(line -> line.replace("start", "stop"))
                            .toList());
        } finally {
            TestComponents.order = null;
        }
    }
}
