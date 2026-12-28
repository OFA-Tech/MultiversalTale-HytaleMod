package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.GiveUpModule.Answer;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSender;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.OtherMovement;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.Lang;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GiveUpModuleTest {

    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeBody body = new FakeBody(new Spot("test_space", 0, 0, 0));
    private final FakeFloatingBody floater = new FakeFloatingBody(body.player());
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private Floating.Turn tick;
    private GiveUpModule giveUp;
    private boolean fighting;
    private boolean movesOtherwise;
    private final Map<String, java.util.function.Predicate<net.ofatech.multiversaltale.domain.model.PlayerId>> acts =
            new HashMap<>();

    @BeforeEach
    void start() {
        Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space()), List.of()));
        PlaceExposure exposure = new PlaceExposure(places, SettledAir.of(places));
        DangerModule dangers = new DangerModule(
                exposure,
                turns::add,
                new Dangers(new RecordingLog()),
                NoZones.make(),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        DriftModule drifting = new DriftModule(
                places,
                everyTick -> tick = everyTick,
                new OpenBodies(places, null, null),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        giveUp = new GiveUpModule(turns::add, drifting, dangers, clock, events);
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(PlaceSettings.class, settings);
        offered.put(Combat.class, (Combat) player -> fighting);
        offered.put(
                net.ofatech.multiversaltale.domain.ports.game.ActGuards.class,
                (net.ofatech.multiversaltale.domain.ports.game.ActGuards) (held, reason, wayOut) -> {
                    acts.put(wayOut + " " + reason, held);
                    return () -> acts.remove(wayOut + " " + reason);
                });
        offered.put(OtherMovement.class, (OtherMovement) player -> movesOtherwise);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, null);
        List.of(dangers, drifting, giveUp).forEach(module -> {
            module.setup(context);
            module.start(context);
        });
        tick.take(floater, 1 / 30.0);
    }

    @Test
    void aStrandedPlayerIsAskedAndThenDiesOnce() {
        List<String> gone = new java.util.ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.GaveUp.class, e -> gone.add("gave up"));
        seconds(10);

        assertThat(giveUp.ask(body.player())).isEqualTo(Answer.OK);
        seconds(1);
        assertThat(body.deaths).isZero();

        assertThat(giveUp.confirm(body.player())).isEqualTo(Answer.OK);
        seconds(1);
        assertThat(body.deaths).isEqualTo(1);

        body.dead = true;
        seconds(1);
        body.dead = false;
        assertThat(giveUp.stranded(body.player())).isFalse();
        seconds(20);
        assertThat(body.deaths).isEqualTo(1);
        assertThat(gone).containsExactly("gave up");
    }

    @Test
    void givingUpReachesOtherModsOnTheNewsThread() throws Exception {
        java.util.concurrent.CompletableFuture<Thread> told = new java.util.concurrent.CompletableFuture<>();
        events.subscribe(
                net.ofatech.multiversaltale.domain.event.GaveUp.class, e -> told.complete(Thread.currentThread()));
        events.handOffWhen(() -> false);
        seconds(10);
        giveUp.ask(body.player());
        seconds(1);
        giveUp.confirm(body.player());
        seconds(1);

        assertThat(told).succeedsWithin(java.time.Duration.ofSeconds(5)).isNotSameAs(Thread.currentThread());
        events.clear();
    }

    @Test
    void aStrandedPlayerIsHeldFromActingButKeepsTheSpaceCommand() {
        var held = acts.get("space multiversaltale.space.held");
        seconds(9);
        assertThat(held.test(body.player())).isFalse();
        seconds(1);
        assertThat(held.test(body.player())).isTrue();

        giveUp.shutdown();
        assertThat(acts).isEmpty();
    }

    @Test
    void onlyAfterTenSecondsWithoutAWayToMove() {
        seconds(9);
        assertThat(giveUp.ask(body.player())).isEqualTo(Answer.NOT_STRANDED);

        body.blockInReach = true;
        seconds(1);
        body.blockInReach = false;
        seconds(9);
        assertThat(giveUp.ask(body.player())).isEqualTo(Answer.NOT_STRANDED);

        seconds(1);
        assertThat(giveUp.ask(body.player())).isEqualTo(Answer.OK);
    }

    @Test
    void gasOrAnotherWayToMoveIsNotStranded() {
        body.suit = Optional.of(Suit.basic(10));
        seconds(20);
        assertThat(giveUp.stranded(body.player())).isFalse();

        body.suit = Optional.of(Suit.basic(9));
        movesOtherwise = true;
        seconds(20);
        assertThat(giveUp.stranded(body.player())).isFalse();

        movesOtherwise = false;
        seconds(10);
        assertThat(giveUp.stranded(body.player())).isTrue();
    }

    @Test
    void aPassedOutPlayerIsStrandedWhateverGasAndThrustersTheirSuitHas() {
        body.suit = Optional.of(new Suit(Map.of(), 600, 600, true));
        seconds(22);
        assertThat(giveUp.stranded(body.player())).isFalse();

        settings.speed(Danger.PRESSURE, 1);
        seconds(22);

        assertThat(giveUp.stranded(body.player())).isTrue();
    }

    @Test
    void aPlayerWhoStandsIsNotStranded() {
        floater.canFloat = false;
        tick.take(floater, 1 / 30.0);

        seconds(20);

        assertThat(giveUp.stranded(body.player())).isFalse();
    }

    @Test
    void refusedInAFightAtEveryStep() {
        seconds(10);
        fighting = true;
        assertThat(giveUp.ask(body.player())).isEqualTo(Answer.IN_FIGHT);

        fighting = false;
        giveUp.ask(body.player());
        fighting = true;
        assertThat(giveUp.confirm(body.player())).isEqualTo(Answer.IN_FIGHT);

        fighting = false;
        giveUp.confirm(body.player());
        fighting = true;
        seconds(1);
        fighting = false;
        seconds(5);
        assertThat(body.deaths).isZero();
    }

    @Test
    void otherModsLetAStrandedPlayerGiveUpThroughTheApi() {
        SpaceApiService api = new SpaceApiService(null, null, null, null, giveUp, null);
        seconds(10);

        assertThat(api.giveUp(body.player())).isTrue();
        seconds(1);

        assertThat(body.deaths).isEqualTo(1);
    }

    @Test
    void theApiLetsNobodyDieWhomTheCommandWouldRefuse() {
        SpaceApiService api = new SpaceApiService(null, null, null, null, giveUp, null);
        assertThat(api.giveUp(body.player())).isFalse();
        seconds(10);
        fighting = true;
        assertThat(api.giveUp(body.player())).isFalse();
        fighting = false;
        seconds(2);

        assertThat(body.deaths).isZero();
    }

    @Test
    void rescuedBetweenTheAnswerAndTheDeath() {
        seconds(10);
        giveUp.ask(body.player());
        giveUp.confirm(body.player());

        body.blockInReach = true;
        seconds(1);
        body.blockInReach = false;
        seconds(20);

        assertThat(body.deaths).isZero();
    }

    @Test
    void theAnswerNeedsAQuestionFromTheLastHalfMinute() {
        seconds(10);
        assertThat(giveUp.confirm(body.player())).isEqualTo(Answer.NOT_ASKED);

        giveUp.ask(body.player());
        clock.now = clock.now.plusSeconds(30);

        assertThat(giveUp.confirm(body.player())).isEqualTo(Answer.NOT_ASKED);
    }

    @Test
    void leavingKeepsTheWaitAndForgetsTheQuestion() {
        seconds(10);
        giveUp.ask(body.player());

        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));

        assertThat(giveUp.confirm(body.player())).isEqualTo(Answer.NOT_ASKED);
        assertThat(giveUp.stranded(body.player())).isTrue();
    }

    @Test
    void theCommandAsksFirstAndEveryAnswerHasAText() {
        assertThat(space("giveup")).isEqualTo("multiversaltale.space.giveup.not_stranded");
        seconds(10);
        assertThat(space("giveup confirm")).isEqualTo("multiversaltale.space.giveup.not_asked");
        fighting = true;
        assertThat(space("giveup")).isEqualTo("multiversaltale.space.giveup.in_fight");
        fighting = false;
        assertThat(space(" GiveUp ")).isEqualTo("multiversaltale.space.giveup.asks");
        assertThat(space("dance")).isEqualTo("multiversaltale.space.usage");
        seconds(1);
        assertThat(body.deaths).isZero();

        assertThat(space("giveup confirm")).isEqualTo("multiversaltale.space.giveup.done");
        seconds(1);
        assertThat(body.deaths).isEqualTo(1);
    }

    private String space(String action) {
        SpaceCommand command = new SpaceCommand(
                giveUp,
                null,
                null,
                (player, key) -> {
                    assertThat(Lang.read("en-US")).containsKey(key);
                    return key;
                },
                null,
                null,
                null);
        CommandContext context = new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(new PlayerInfo(body.player(), "Ana"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of(action);
            }
        };
        return command.execute(context).value().text().orElseThrow();
    }

    private void seconds(int count) {
        for (int i = 0; i < count; i++) {
            turns.forEach(turn -> turn.accept(body));
        }
    }

    private static PlaceSheet space() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "test:space",
                "name",
                "none",
                "weather",
                unknown,
                new Fact.Known<>(0.0, "", Optional.empty()),
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                true,
                List.of());
    }
}
