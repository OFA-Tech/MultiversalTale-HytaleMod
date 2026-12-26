package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.SkyEventEnded;
import net.ofatech.multiversaltale.domain.event.SkyEventStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeSkyFiles;
import net.ofatech.multiversaltale.fakes.FakeSkyTables;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.Lang;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The faults the lead's review of the sky events found. A night of day 3 runs from 2.8 to 3.2. */
class SkyReviewTest {

    private static final String MAIN = "default";
    private static final String A = "MT_A";
    private static final String B = "MT_B";

    private final PlayerId admin = new PlayerId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private final RecordingLog log = new RecordingLog();
    private final FakeClock clock = new FakeClock();
    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakeMessenger messenger = new FakeMessenger();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final DomainEventBus events = new DomainEventBus(log);
    private final FakeSkyWorlds worlds = new FakeSkyWorlds(MAIN, A, B, "Admins_Rain");
    private final SkyEntries entries = new SkyEntries(new FakeSkyFiles(), log, clock);
    private final List<String> said = new ArrayList<>();
    private final List<String> recorded = new ArrayList<>();
    private Places places;
    private SkyRunner runner;

    @TempDir
    Path folder;

    @BeforeEach
    void setUp() {
        entries.start(new FakeSkyTables());
        places = Places.withoutOwners(() -> new PlaceFiles(PlaceFiles.shipped(), folder, log).load());
        events.subscribe(SkyEventStarted.class, e -> said.add("+" + e.event().id()));
        events.subscribe(SkyEventEnded.class, e -> said.add("-" + e.event().id() + " " + e.why()));
        runner = new SkyRunner(
                entries,
                places,
                world -> true,
                clocks,
                worlds,
                messenger,
                (player, key) -> key.endsWith("sky.soon") ? "soon {event}" : key,
                (player, permission) -> true,
                events,
                new net.ofatech.multiversaltale.fakes.FakeCrops());
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                if (capability == net.ofatech.multiversaltale.domain.ports.game.SkyHistory.class) {
                    return Optional.of(capability.cast(history()));
                }
                return capability == PlaceSettings.class ? Optional.of(capability.cast(settings)) : Optional.empty();
            }
        };
        runner.start(new ModuleContext(capabilities, null, events, scheduler, log));
        clocks.times.put(MAIN, SkyModel.time(2.5));
        worlds.players.put(MAIN, List.of(admin));
    }

    private void at(double day) {
        clocks.main = SkyModel.time(day);
        scheduler.runAll();
    }

    private Subscription night(String id, String weather, int priority, String place) {
        SkyEvent.Builder event =
                SkyEvent.builder(id, id, SkyMoment.NIGHT).weather(weather).places(place);
        return entries.events().add("test", priority, event.build());
    }

    private Subscription night(String id, String weather) {
        return night(id, weather, 0, SkyEvent.MAIN_WORLD);
    }

    private String moon() {
        return places.get("multiversaltale:moon").orElseThrow().worldName();
    }

    private List<String> soon() {
        return messenger.textsTo(admin).stream()
                .filter(text -> text.startsWith("soon"))
                .toList();
    }

    @Test
    void thePermissionIsTheOneTheDocsName() {
        assertThat(SkyRunner.RUN).isEqualTo("ofatech.multiversaltale.sky.run");
    }

    @Test
    void weatherStillWaitingForItsWorldIsNotSetAfterShutdown() {
        night("test:a", A);
        worlds.queued = true;
        at(3.0);

        runner.shutdown();
        worlds.run();

        assertThat(worlds.forced).isEmpty();
    }

    @Test
    void aTurnThatHandsWeatherOverAfterShutdownDoesNotSetIt() {
        night("test:a", A);
        worlds.queued = true;
        worlds.onHandOver = runner::shutdown;
        at(3.0);

        worlds.run();

        assertThat(worlds.forced).isEmpty();
    }

    @Test
    void aWeatherBeingSetWhileWeShutDownIsStillPutBack() {
        night("test:a", A);
        worlds.queued = true;
        at(3.0);
        worlds.onForce = runner::shutdown;

        worlds.run();
        worlds.run();

        assertThat(worlds.forced).isEmpty();
    }

    @Test
    void aChangedListIsSearchedAgain() {
        Subscription first = night("test:a", A);
        at(2.5);
        assertThat(runner.next(MAIN, "test:a")).contains(SkyModel.time(2.8));

        first.close();
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:a", "a", SkyMoment.FULL_MOON).build());

        assertThat(runner.next(MAIN, "test:a")).isPresent().get().isNotEqualTo(SkyModel.time(2.8));
    }

    @Test
    void theNextEclipseFollowsAChangeOfTheEclipseChoiceAtOnce() {
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:sun", "sun", SkyMoment.SOLAR_ECLIPSE)
                                .weather(A)
                                .places(SkyEvent.MAIN_WORLD)
                                .build());
        at(2.5);
        var usual = runner.next(MAIN, "test:sun").orElseThrow();

        settings.moreEclipses = true;
        at(2.51);
        var more = runner.next(MAIN, "test:sun").orElseThrow();

        settings.moreEclipses = false;
        at(2.52);

        assertThat(more).isNotEqualTo(usual);
        assertThat(runner.next(MAIN, "test:sun")).contains(usual);
    }

    @Test
    void anEventStartedByHandFollowsAChangeOfItsWeather() {
        Subscription first = night("test:a", A);
        at(2.5);
        assertThat(runner.start(admin, MAIN, "test:a").isSuccess()).isTrue();
        at(2.51);

        first.close();
        night("test:a", B);
        at(2.52);

        assertThat(worlds.forced).containsEntry(MAIN, B);
    }

    @Test
    void oneClosingWorldDoesNotSkipTheRestoreOfTheOthers() {
        night("test:a", A);
        night("test:moon", B, 0, "multiversaltale:moon");
        clocks.times.put(moon(), SkyModel.time(3));
        at(3.0);
        assertThat(worlds.forced).hasSize(2);

        for (String broken : List.of(MAIN, moon())) {
            worlds.broken.clear();
            worlds.broken.add(broken);
            runner.shutdown();
        }

        assertThat(worlds.forced).isEmpty();
    }

    @Test
    void oneBrokenWorldLosesOnlyItsOwnTurn() {
        night("test:a", A);
        night("test:moon", B, 0, "multiversaltale:moon");
        clocks.unreadable = moon();

        at(3.0);

        assertThat(worlds.forced).containsEntry(MAIN, A);
        assertThat(said).containsExactly("+test:a");
    }

    @Test
    void theNoticeComesWhenOneHourBeforePassesBetweenTwoLooks() {
        night("test:a", A);
        at(2.7);
        at(2.77);
        at(2.78);

        assertThat(soon()).containsExactly("soon test:a");
    }

    @Test
    void theFirstLookSendsNoNotice() {
        night("test:a", A);
        at(2.78);
        at(2.79);

        assertThat(soon()).isEmpty();
    }

    @Test
    void noNoticeForAWeatherThatDoesNotExist() {
        night("test:a", "Nowhere");
        at(2.7);
        at(2.77);

        assertThat(soon()).isEmpty();
    }

    @Test
    void noNoticeForAnEventAFixedWeatherWillHide() {
        night("test:a", A);
        worlds.forced.put(MAIN, "Admins_Rain");
        at(2.7);
        at(2.77);

        assertThat(soon()).isEmpty();
    }

    @Test
    void aStoppedHigherEventDoesNotHideTheNoticeOfALowerOne() {
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:long", "long", SkyMoment.FULL_MOON)
                                .minutes(4320)
                                .rank(5)
                                .build());
        night("test:a", A);
        at(2.5);
        double start = SkyModel.days(runner.next(MAIN, "test:long").orElseThrow());
        at(start + 0.1);
        assertThat(runner.stop(admin, MAIN).isSuccess()).isTrue();
        at(start + 0.9);
        at(start + 0.97);

        assertThat(soon()).contains("soon test:a");
    }

    @Test
    void withTheServerSwitchOffNoOrdinaryNoticeComes() {
        night("test:a", A);
        settings.skyNotices = false;
        at(2.7);
        at(2.77);
        at(2.78);

        assertThat(soon()).isEmpty();
    }

    @Test
    void anEventThatAsksForNoWarningGetsNone() {
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:quiet", "quiet", SkyMoment.NIGHT)
                                .weather(A)
                                .warn(false)
                                .build());
        at(2.7);
        at(2.77);
        at(2.78);

        assertThat(soon()).isEmpty();
    }

    @Test
    void aPlayerWhoSwitchedNoticesOffGetsNone() {
        night("test:a", A);
        settings.muted.add(admin);
        at(2.7);
        at(2.77);

        assertThat(soon()).isEmpty();
    }

    @Test
    void aWeatherChangedWhileTheEventRunsReplacesTheOldLook() {
        Subscription first = night("test:a", A);
        at(3.0);

        first.close();
        night("test:a", B);
        at(3.01);

        assertThat(worlds.forced).containsEntry(MAIN, B);
        assertThat(said).containsExactly("+test:a", "-test:a REPLACED", "+test:a");
    }

    @Test
    void theNextTimeIsSearchedOnceUntilItIsPassed() {
        night("test:a", A);
        at(2.5);

        runner.sight(MAIN);
        runner.sight(MAIN);
        assertThat(runner.next(MAIN, "test:a")).contains(SkyModel.time(2.8));
        assertThat(runner.searches).isEqualTo(1);

        at(2.9);
        assertThat(runner.next(MAIN, "test:a")).contains(SkyModel.time(3.8));
        assertThat(runner.searches).isEqualTo(2);

        at(2.5);
        assertThat(runner.next(MAIN, "test:a")).contains(SkyModel.time(2.8));
    }

    @Test
    void aStopButtonOnAnOldPageDoesNotStopWhatCameAfter() {
        night("test:a", A);
        at(3.0);
        String seen = runner.sight(MAIN).orElseThrow().shown().orElseThrow();
        at(4.0);

        assertThat(runner.stop(admin, MAIN, seen).isSuccess()).isFalse();
        assertThat(runner.now(MAIN)).isPresent();
        assertThat(runner.stop(admin, MAIN).isSuccess()).isTrue();
    }

    @Test
    void everyTextIsInEveryLanguage() {
        assertThat(Lang.read("es-ES").keySet()).isEqualTo(Lang.read("en-US").keySet());
        assertThat(Lang.read("pt-BR").keySet()).isEqualTo(Lang.read("en-US").keySet());
    }

    private net.ofatech.multiversaltale.domain.ports.game.SkyHistory history() {
        return new net.ofatech.multiversaltale.domain.ports.game.SkyHistory() {
            @Override
            public void started(PlayerId player, String world, String event) {
                record("started " + event, world);
            }

            @Override
            public void stopped(PlayerId player, String world, String event) {
                record("stopped " + event, world);
            }
        };
    }

    /** As History does, it tells a listener at once, who asks us something from its own thread. */
    private void record(String line, String world) {
        Thread listener = new Thread(() -> runner.now(world));
        listener.start();
        try {
            listener.join(2000);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        recorded.add(line + (listener.isAlive() ? " under our lock" : ""));
    }

    @Test
    void historyIsToldOutsideOurLock() {
        night("test:a", A);
        at(1.0);

        runner.start(admin, MAIN, "test:a");
        runner.stop(admin, MAIN);

        assertThat(recorded).containsExactly("started test:a", "stopped test:a");
    }

    @Test
    void anEventThatEndsByItselfRecordsNothing() {
        night("test:a", A);
        at(3.0);
        at(3.5);

        assertThat(said).containsExactly("+test:a", "-test:a OVER");
        assertThat(recorded).isEmpty();
    }

    @Test
    void aClosedWorldsEventStartsOnceAfterItOpensAgain() {
        night("test:a", A);
        at(3.0);
        clocks.times.remove(MAIN);
        worlds.forced.clear();
        at(3.01);
        clocks.times.put(MAIN, SkyModel.time(3.02));
        at(3.02);
        at(3.03);

        assertThat(said).containsExactly("+test:a", "-test:a STOPPED", "+test:a");
        assertThat(worlds.forced).containsEntry(MAIN, A);
    }

    @Test
    void aWorldThatClosesAndOpensBetweenTwoTurnsStartsItsEventOnceAgain() {
        night("test:a", A);
        at(3.0);
        worlds.openings.put(MAIN, 2L);
        worlds.forced.clear();
        at(3.01);
        at(3.02);

        assertThat(said).containsExactly("+test:a", "-test:a STOPPED", "+test:a");
        assertThat(worlds.forced).containsEntry(MAIN, A);
    }

    @Test
    void commandsAnswerWhenTheClockCannotBeRead() {
        night("test:a", A);
        clocks.unreadable = "main";

        assertThat(runner.start(admin, MAIN, "test:a").isFailure()).isTrue();
        assertThat(runner.next(MAIN, "test:a")).isEmpty();
        assertThat(runner.moon(MAIN)).isEmpty();
        assertThat(runner.season(MAIN)).isEmpty();
    }
}
