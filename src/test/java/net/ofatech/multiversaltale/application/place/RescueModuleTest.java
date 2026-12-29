package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.api.SpaceApi;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.RescueModule.Answer;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.Drifting;
import net.ofatech.multiversaltale.domain.event.EmergencyCalled;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Rescued;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.EmergencyCall;
import net.ofatech.multiversaltale.domain.model.space.SpaceState;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSender;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.CallDisplay;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerData;
import net.ofatech.multiversaltale.fakes.FakePlayers;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RescueModuleTest {

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private final Someone ana = new Someone(0);
    private final Someone ben = new Someone(3);
    private Floating.Turn tick;
    private final FakeClock clock = new FakeClock();
    private CallModule calls;
    private DriftModule drifting;
    private RescueModule rescue;
    private DangerModule dangers;
    private Dangers registry;

    /** A player floating in open space in a suit. */
    private static final class Someone {
        final FakeBody body;
        final FakeFloatingBody floating;

        Someone(double x) {
            body = new FakeBody(new Spot("test_space", x, 0, 0));
            floating = new FakeFloatingBody(body.player());
            floating.position = new Vec(x, 0, 0);
        }

        PlayerId id() {
            return body.player();
        }

        double gas() {
            return body.suit.orElseThrow().gas();
        }
    }

    @BeforeEach
    void start() {
        Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space()), List.of()));
        registry = new Dangers(new RecordingLog());
        dangers = new DangerModule(
                new PlaceExposure(places, SettledAir.of(places)), turns::add, registry, NoZones.make(), events);
        drifting = new DriftModule(places, everyTick -> tick = everyTick, new OpenBodies(places, null, null), events);
        calls = new CallModule(
                turns::add, places, drifting, dangers, new FakePlayerData(), clock, source -> {}, events);
        rescue = new RescueModule(turns::add, drifting, calls, dangers, events);
        Capabilities none = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                if (capability == PlaceSettings.class) {
                    return Optional.of(capability.cast(settings));
                }
                return capability == CallDisplay.class ? Optional.of(capability.cast(silent())) : Optional.empty();
            }
        };
        ModuleContext context = new ModuleContext(none, null, events, null, new RecordingLog());
        List.of(dangers, drifting, calls, rescue).forEach(module -> {
            module.setup(context);
            module.start(context);
        });
        ana.body.suit = Optional.of(Suit.basic(400));
        ben.body.suit = Optional.of(Suit.basic(100));
        ticks(1);
        second();
    }

    @Test
    void sharingAirMovesHalfOfTheDifference() {
        assertThat(rescue.shareAir(ana.id(), ben.id())).isEqualTo(Answer.SHARED);
        second();
        second();

        assertThat(ana.gas()).isEqualTo(250);
        assertThat(ben.gas()).isEqualTo(250);
    }

    @Test
    void theButtonsOfThePageAskTheLimitsAgainOnEveryPress() {
        FakePlayers players = new FakePlayers();
        players.join(new PlayerInfo(ben.id(), "Ben"));
        MenuModule menu = new MenuModule(null, null, rescue, players, (who, key) -> key, null);

        assertThat(menu.help(ana.id(), ben.id(), true)).isEqualTo("multiversaltale.space.help.not_calling");
        assertThat(menu.help(ana.id(), ben.id(), false)).isEqualTo("multiversaltale.space.help.shared");
        ben.floating.position = new Vec(4.5, 0, 0);
        ticks(1);
        assertThat(menu.help(ana.id(), ben.id(), false)).isEqualTo("multiversaltale.space.help.too_far");
        assertThat(menu.help(ana.id(), ben.id(), true)).isEqualTo("multiversaltale.space.help.too_far");
        assertThat(menu.stopHelping(ana.id())).isEqualTo("multiversaltale.space.help.not_helping");
    }

    @Test
    void someoneAtExactlyFourBlocksIsInReachAndJustBeyondIsNot() {
        ben.floating.position = new Vec(4, 0, 0);
        ticks(1);
        assertThat(rescue.shareAir(ana.id(), ben.id())).isEqualTo(Answer.SHARED);
        assertThat(rescue.pull(ana.id(), ben.id())).isEqualTo(Answer.NOT_CALLING);

        ben.floating.position = new Vec(4.001, 0, 0);
        ticks(1);
        assertThat(rescue.shareAir(ana.id(), ben.id())).isEqualTo(Answer.TOO_FAR);
        assertThat(rescue.pull(ana.id(), ben.id())).isEqualTo(Answer.TOO_FAR);
    }

    @Test
    void aPassedOutPlayerIsPulledWithoutHavingCalled() {
        ben.body.suit = Optional.of(Suit.basic(0));
        settings.speed(Danger.PRESSURE, 1);
        for (int i = 0; i < 12; i++) {
            second();
        }
        assertThat(dangers.passedOut(ben.id())).isTrue();
        assertThat(calls.calling(ben.id())).isFalse();

        assertThat(rescue.pull(ana.id(), ben.id())).isEqualTo(Answer.PULLING);
    }

    @Test
    void airGivenIsOnlyWhatTheOtherSuitCanHold() {
        Suit big = Suit.basic(600);
        ana.body.suit = Optional.of(big);
        ben.body.suit = Optional.of(new Suit(big.covers(), 100, 150, true));
        second();

        assertThat(rescue.shareAir(ana.id(), ben.id())).isEqualTo(Answer.SHARED);
        second();
        second();

        assertThat(ben.gas()).isEqualTo(150);
        assertThat(ana.gas()).isEqualTo(550);
    }

    @Test
    void airIsOnlyEverGivenNeverTaken() {
        assertThat(rescue.shareAir(ben.id(), ana.id())).isEqualTo(Answer.NOTHING_TO_SHARE);
        second();

        assertThat(ana.gas()).isEqualTo(400);
        assertThat(ben.gas()).isEqualTo(100);
    }

    @Test
    void airNeedsTwoSuitsAndARescuerCloseBy() {
        ben.body.suit = Optional.empty();
        second();
        assertThat(rescue.shareAir(ana.id(), ben.id())).isEqualTo(Answer.NO_SUIT);

        ben.floating.position = new Vec(4.5, 0, 0);
        ticks(1);
        assertThat(rescue.shareAir(ana.id(), ben.id())).isEqualTo(Answer.TOO_FAR);

        assertThat(rescue.shareAir(ana.id(), ana.id())).isEqualTo(Answer.NOT_FLOATING);
    }

    @Test
    void airNobodyCanTakeAnyMoreStaysWithTheGiver() {
        rescue.shareAir(ana.id(), ben.id());
        events.publish(new PlayerLeft(new PlayerInfo(ben.id(), "Ben")));
        second();

        assertThat(ana.gas()).isEqualTo(400);
    }

    @Test
    void nobodyWhoIsAwakeAndHasNotCalledCanBePulled() {
        assertThat(rescue.pull(ana.id(), ben.id())).isEqualTo(Answer.NOT_CALLING);
    }

    @Test
    void everyClickOnTheHubIsCheckedAgain() {
        FakePlayers players = new FakePlayers();
        players.join(new PlayerInfo(ben.id(), "Ben"));
        MenuModule menu = new MenuModule(null, null, rescue, players, (player, key) -> key, null);
        String said = "multiversaltale.space.help.";

        // The page was drawn while Ben could be helped; each click asks what holds now.
        assertThat(menu.help(ana.id(), ben.id(), true)).isEqualTo(said + "not_calling");
        ben.floating.position = new Vec(50, 0, 0);
        ticks(1);
        assertThat(menu.help(ana.id(), ben.id(), false)).isEqualTo(said + "too_far");
        assertThat(menu.stopHelping(ana.id())).isEqualTo(said + "not_helping");
        players.leave(ben.id());
        assertThat(menu.help(ana.id(), ben.id(), true)).isEqualTo(said + "unknown");
    }

    @Test
    void whoeverCalledIsPulledAlongUntilLetGoWhichEndsTheCall() {
        call(ben);
        assertThat(rescue.pull(ana.id(), ben.id())).isEqualTo(Answer.PULLING);
        drifting.steer(ana.id(), new Vec(-5, 0, 0));
        ticks(150);

        assertThat(ben.floating.position.x() - ana.floating.position.x()).isBetween(0.0, 4.0);
        assertThat(ana.floating.position.x()).isLessThan(-20);

        assertThat(rescue.letGo(ben.id())).isEqualTo(Answer.LET_GO);
        assertThat(calls.calling(ben.id())).isFalse();
        drifting.steer(ana.id(), new Vec(5, 0, 0));
        double before = ben.floating.position.x();
        ticks(30);

        // What they had while pulled stays theirs; nothing steers them any more.
        assertThat(ben.floating.position.x()).isLessThan(before);
    }

    @Test
    void whoeverPullsCannotEndTheCallByLettingGo() {
        call(ben);
        rescue.pull(ana.id(), ben.id());

        assertThat(rescue.letGo(ana.id())).isEqualTo(Answer.LET_GO);

        assertThat(calls.calling(ben.id())).isTrue();
    }

    @Test
    void nobodyIsTakenAwayFromWhoeverIsPullingThem() {
        Someone cora = third();
        call(ben);
        rescue.pull(ana.id(), ben.id());

        assertThat(rescue.pull(cora.id(), ben.id())).isEqualTo(Answer.BEING_PULLED);
        assertThat(rescue.letGo(cora.id())).isEqualTo(Answer.NOT_HELPING);
        // Whoever has them may ask again.
        assertThat(rescue.pull(ana.id(), ben.id())).isEqualTo(Answer.PULLING);
    }

    @Test
    void pullsNeverGoInACircle() {
        Someone cora = third();
        call(ana);
        call(ben);
        call(cora);
        rescue.pull(ana.id(), ben.id());

        assertThat(rescue.pull(ben.id(), ana.id())).isEqualTo(Answer.CIRCLE);

        rescue.pull(ben.id(), cora.id());
        assertThat(rescue.pull(cora.id(), ana.id())).isEqualTo(Answer.CIRCLE);
    }

    private Someone third() {
        Someone cora = new Someone(1);
        tick.take(cora.floating, 1 / 30.0);
        turns.forEach(turn -> turn.accept(cora.body));
        return cora;
    }

    @Test
    void airIsNotHandedToSomeoneWhoDriftedOffMeanwhile() {
        rescue.shareAir(ana.id(), ben.id());
        ben.floating.position = new Vec(30, 0, 0);
        ticks(1);
        second();

        assertThat(ana.gas()).isEqualTo(400);
    }

    @Test
    void theGripIsLostWhenTheyGetFarApart() {
        call(ben);
        rescue.pull(ana.id(), ben.id());
        ana.floating.position = new Vec(30, 0, 0);
        ticks(2);

        assertThat(rescue.letGo(ben.id())).isEqualTo(Answer.NOT_HELPING);
        assertThat(calls.calling(ben.id())).isTrue();
    }

    @Test
    void aPlayerWhoLeavesIsNoLongerPulledOrPulling() {
        call(ben);
        rescue.pull(ana.id(), ben.id());

        // No tick runs after this, which would end the pull by itself.
        events.publish(new PlayerLeft(new PlayerInfo(ana.id(), "Ana")));

        assertThat(rescue.letGo(ben.id())).isEqualTo(Answer.NOT_HELPING);
    }

    private static CallDisplay silent() {
        return new CallDisplay() {
            @Override
            public void received(PlayerId player, EmergencyCall call) {}

            @Override
            public void calledForYou(PlayerId caller) {}
        };
    }

    @Test
    void theHelpCommandSharesPullsAndLetsGoByName() {
        FakePlayers players = new FakePlayers();
        PlayerInfo helper = new PlayerInfo(ana.id(), "Ana");
        PlayerInfo lost = new PlayerInfo(ben.id(), "Ben");
        players.join(helper);
        players.join(lost);
        SpaceCommand command = new SpaceCommand(null, calls, null, (who, key) -> key, rescue, players, null);

        assertThat(run(command, helper, "help Ben")).endsWith("help.shared");
        assertThat(run(command, helper, "help nobody")).endsWith("help.unknown");
        assertThat(run(command, helper, "help Ben pull")).endsWith("help.not_calling");
        call(ben);
        assertThat(run(command, helper, "help  Ben  Pull")).endsWith("help.pulling");
        assertThat(run(command, lost, "help stop")).endsWith("help.let_go");
        assertThat(run(command, helper, "help")).endsWith("usage");
    }

    private static String run(SpaceCommand command, PlayerInfo sender, String action) {
        CommandContext context = new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(sender);
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of(action);
            }
        };
        return command.execute(context).value().text().orElseThrow();
    }

    @Test
    void otherModsHearOfADriftACallAndARescue() {
        List<DomainEvent> heard = new ArrayList<>();
        events.subscribe(DomainEvent.class, heard::add);
        Someone cora = new Someone(1);
        tick.take(cora.floating, 1 / 30.0);
        ticks(1);
        assertThat(heard).containsExactly(new Drifting(cora.id()));

        heard.clear();
        call(ben);
        rescue.pull(ana.id(), ben.id());
        rescue.shareAir(ana.id(), ben.id());
        second();
        assertThat(heard).containsExactly(new EmergencyCalled(ben.id()), new Rescued(ben.id(), ana.id()));
    }

    @Test
    void aHelperIsToldOfOnceForEachTroubleHoweverOftenTheyHelp() {
        List<Rescued> heard = new ArrayList<>();
        events.subscribe(Rescued.class, heard::add);
        call(ben);
        for (int i = 0; i < 3; i++) {
            rescue.pull(ana.id(), ben.id());
            rescue.letGo(ana.id());
            rescue.shareAir(ana.id(), ben.id());
            second();
        }
        assertThat(heard).containsExactly(new Rescued(ben.id(), ana.id()));

        // Their own word ends this trouble; a new call is a new one, and only then.
        rescue.pull(ana.id(), ben.id());
        rescue.letGo(ben.id());
        ben.body.suit = Optional.of(Suit.basic(50));
        second();
        rescue.shareAir(ana.id(), ben.id());
        second();
        assertThat(heard).hasSize(1);

        clock.now = clock.now.plusSeconds(3600);
        call(ben);
        rescue.pull(ana.id(), ben.id());
        assertThat(heard).hasSize(2);
    }

    @Test
    void whatTurnsTellOfSpaceReachesOtherModsOnTheNewsThread() throws Exception {
        Map<Class<?>, Thread> told = new ConcurrentHashMap<>();
        CountDownLatch all = new CountDownLatch(3);
        events.subscribe(DomainEvent.class, event -> {
            if (told.put(event.getClass(), Thread.currentThread()) == null) {
                all.countDown();
            }
        });
        events.handOffWhen(() -> false);
        tick.take(new Someone(1).floating, 1 / 30.0);
        ticks(1);
        call(ben);
        rescue.pull(ana.id(), ben.id());

        assertThat(all.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(told)
                .containsOnlyKeys(Drifting.class, EmergencyCalled.class, Rescued.class)
                .doesNotContainValue(Thread.currentThread());
        events.clear();
    }

    @Test
    void otherModsCanAskPushAndRescueThroughTheApi() {
        SpaceModule screens = new SpaceModule(
                turns::add,
                drifting,
                dangers,
                registry,
                calls,
                (player, screen) -> {},
                (player, key) -> key,
                null,
                null,
                null,
                null);
        SpaceApi api = new SpaceApiService(screens, drifting, calls, rescue, null, null);

        SpaceState state = api.state(ana.id());
        assertThat(state.gasPercent()).hasValue(66);
        assertThat(state.speed()).hasValue(0);

        api.push(ana.id(), new Vec(3, 0, 0));
        api.push(ana.id(), new Vec(1, 0, 0));
        api.push(ana.id(), new Vec(Double.NaN, 0, 0));
        ticks(1);
        assertThat(ana.floating.moving).isEqualTo(new Vec(4, 0, 0));
        api.push(ana.id(), new Vec(500, 0, 0));
        ticks(1);
        assertThat(ana.floating.moving.length()).isEqualTo(20);

        ticks(1);
        assertThat(api.call(ben.id(), SpaceApi.To.NEAR)).isTrue();
        assertThat(api.pull(ana.id(), ana.id())).isFalse();
    }

    private SpaceApi api() {
        return new SpaceApiService(null, drifting, calls, rescue, null, null);
    }

    @Test
    void otherModsShareAirThroughTheApi() {
        assertThat(api().shareAir(ana.id(), ben.id())).isTrue();
        second();
        second();

        assertThat(ana.gas()).isEqualTo(250);
        assertThat(ben.gas()).isEqualTo(250);
    }

    @Test
    void theApiSharesNoAirWhereTheCommandWouldNot() {
        assertThat(api().shareAir(ben.id(), ana.id())).isFalse();
        ben.floating.position = new Vec(4.5, 0, 0);
        ticks(1);
        assertThat(api().shareAir(ana.id(), ben.id())).isFalse();
        second();
        second();

        assertThat(ana.gas()).isEqualTo(400);
        assertThat(ben.gas()).isEqualTo(100);
    }

    @Test
    void otherModsPullACallerAlongThroughTheApi() {
        call(ben);
        assertThat(api().pull(ana.id(), ben.id())).isTrue();
        api().push(ana.id(), new Vec(-3, 0, 0));
        ticks(30);

        assertThat(ben.floating.position.x()).isLessThan(2.5);
    }

    @Test
    void theApiPullsNobodyWhoHasNotCalled() {
        assertThat(api().pull(ana.id(), ben.id())).isFalse();
        api().push(ana.id(), new Vec(-3, 0, 0));
        ticks(30);

        assertThat(ben.floating.position.x()).isEqualTo(3);
    }

    @Test
    void theApiPushMovesAFloatingPlayerWithoutGas() {
        api().push(ana.id(), new Vec(3, 0, 0));
        ticks(1);

        assertThat(ana.floating.moving).isEqualTo(new Vec(3, 0, 0));
        assertThat(ana.gas()).isEqualTo(400);
    }

    @Test
    void theApiPushesNobodyWhoIsNotFloating() {
        ana.floating.canFloat = false;
        ticks(1);
        api().push(ana.id(), new Vec(3, 0, 0));
        ana.floating.canFloat = true;
        ticks(2);

        assertThat(ana.floating.position.x()).isZero();
    }

    private void call(Someone who) {
        assertThat(calls.call(who.id(), Optional.of(CallModule.To.NEAR))).isEqualTo(CallModule.Answer.SENT);
    }

    /** One tick for both, moving each by the speed they were given. */
    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            for (Someone who : List.of(ana, ben)) {
                tick.take(who.floating, 1 / 30.0);
                if (who.floating.moving != null) {
                    who.floating.position = who.floating.position.plus(who.floating.moving.times(1 / 30.0));
                }
            }
        }
    }

    private void second() {
        turns.forEach(turn -> List.of(ana, ben).forEach(who -> turn.accept(who.body)));
    }

    private static PlaceSheet space() {
        Fact<Double> unknown = new Fact.Unknown<>("");
        return new PlaceSheet(
                "test:space",
                "test:space",
                "none",
                "sky",
                unknown,
                new Fact.Known<>(0.0, "", Optional.empty()),
                new Fact.Unknown<>(""),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                true,
                List.of());
    }
}
