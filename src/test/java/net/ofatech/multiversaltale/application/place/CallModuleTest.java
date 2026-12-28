package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.ofatech.multiversaltale.api.SpaceApi;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.CallModule.Answer;
import net.ofatech.multiversaltale.application.place.CallModule.To;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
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
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSender;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.CallDisplay;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.Groups;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerData;
import net.ofatech.multiversaltale.fakes.Lang;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CallModuleTest {

    private static final Spot HERE = new Spot("test_space", 0, 0, 0);

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeClock clock = new FakeClock();
    private final FakePlayerData data = new FakePlayerData();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeBody ana = new FakeBody(HERE);
    private final FakeBody friend = new FakeBody(new Spot("default", 0, 0, 0));
    private final FakeBody stranger = new FakeBody(new Spot("test_space", 512, 0, 0));
    private final FakeFloatingBody floater = new FakeFloatingBody(ana.player());
    private final Display display = new Display();
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private Set<PlayerId> group = Set.of(friend.player());
    private Floating.Turn tick;
    private Function<PlayerId, List<EmergencyCall>> markers;
    private CallModule calls;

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
        calls = new CallModule(
                turns::add,
                places,
                drifting,
                dangers,
                data,
                clock,
                source -> markers = source,
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(PlaceSettings.class, settings);
        offered.put(CallDisplay.class, display);
        offered.put(Groups.class, (Groups) player -> group);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, null);
        List.of(dangers, drifting, calls).forEach(module -> {
            module.setup(context);
            module.start(context);
        });
        floater.ownSpeed = new Vec(3, 0, 4);
        drift();
        seconds(1);
    }

    private void startCallsWith(PlaceSettings settings) {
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
        calls = new CallModule(
                turns::add,
                places,
                drifting,
                dangers,
                data,
                clock,
                source -> markers = source,
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(PlaceSettings.class, settings);
        offered.put(CallDisplay.class, display);
        offered.put(Groups.class, (Groups) player -> group);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, null);
        List.of(dangers, drifting, calls).forEach(module -> {
            module.setup(context);
            module.start(context);
        });
        floater.ownSpeed = new Vec(3, 0, 4);
        drift();
        seconds(1);
    }

    @Test
    void theSavedCallReachDecidesWhoHearsANearbyCall() {
        RealPlaceSettings near = new RealPlaceSettings();
        near.stored.put("multiversaltale:call-reach", 512);
        startCallsWith(near.settings);

        assertThat(call(To.NEAR)).isEqualTo(Answer.SENT);

        RealPlaceSettings shortReach = new RealPlaceSettings();
        shortReach.stored.put("multiversaltale:call-reach", 100);
        startCallsWith(shortReach.settings);

        assertThat(call(To.NEAR)).isEqualTo(Answer.NOBODY);
    }

    @Test
    void theSavedCallWaitDecidesHowSoonANewCallMayBeMade() {
        RealPlaceSettings settings = new RealPlaceSettings();
        settings.stored.put("multiversaltale:call-wait", 60);
        startCallsWith(settings.settings);

        assertThat(call(To.NEAR)).isEqualTo(Answer.SENT);
        assertThat(call(To.NEAR)).isEqualTo(Answer.TOO_SOON);

        settings.stored.put("multiversaltale:call-wait", 5);
        clock.now = clock.now.plusSeconds(5);
        assertThat(call(To.NEAR)).isEqualTo(Answer.SENT);
    }

    @Test
    void otherModsCallForHelpThroughTheApi() {
        SpaceApiService api = new SpaceApiService(null, null, calls, null, null, null);

        assertThat(api.call(ana.player(), SpaceApi.To.GROUP)).isTrue();
        assertThat(display.receivers()).containsExactly(friend.player());
    }

    @Test
    void theGroupGetsPlacePositionGasAndSpeedWhereverTheyAre() {
        ana.suit = Optional.of(Suit.basic(Suit.BASIC_GAS / 2));
        ana.head = new Spot("test_space", 7, 8, 9);
        seconds(1);

        assertThat(call(To.GROUP)).isEqualTo(Answer.SENT);

        EmergencyCall sent = new EmergencyCall(ana.player(), space(), ana.head, OptionalInt.of(50), 5);
        assertThat(display.received).containsExactly(Map.entry(friend.player(), sent));
    }

    @Test
    void neitherTheCallerNorOfflineMembersHearTheGroupCall() {
        PlayerId offline = PlayerId.of(UUID.randomUUID());
        group = Set.of(ana.player(), offline);
        assertThat(call(To.GROUP)).isEqualTo(Answer.NOBODY);

        group = Set.of(ana.player(), offline, friend.player());
        assertThat(call(To.GROUP)).isEqualTo(Answer.SENT);
        assertThat(display.receivers()).containsExactly(friend.player());
    }

    @Test
    void nearbyMeansWithinReachInTheSameWorldAndNeverTheCaller() {
        assertThat(call(To.NEAR)).isEqualTo(Answer.SENT);
        assertThat(display.receivers()).containsExactly(stranger.player());

        nextMinute();
        stranger.head = new Spot("test_space", 513, 0, 0);
        seconds(1);
        assertThat(call(To.NEAR)).isEqualTo(Answer.NOBODY);

        settings.callReach = 600;
        assertThat(call(To.NEAR)).isEqualTo(Answer.SENT);
    }

    @Test
    void onlyWhileFloating() {
        land();

        assertThat(call(To.NEAR)).isEqualTo(Answer.NOT_FLOATING);
    }

    @Test
    void oneCallAMinuteAndOneNobodyHeardDoesNotCount() {
        group = Set.of();
        assertThat(call(To.GROUP)).isEqualTo(Answer.NOBODY);
        assertThat(call(To.NEAR)).isEqualTo(Answer.SENT);
        clock.now = clock.now.plusSeconds(59);
        assertThat(call(To.NEAR)).isEqualTo(Answer.TOO_SOON);

        clock.now = clock.now.plusSeconds(1);
        assertThat(call(To.NEAR)).isEqualTo(Answer.SENT);

        settings.callWait = 5;
        clock.now = clock.now.plusSeconds(5);
        assertThat(call(To.NEAR)).isEqualTo(Answer.SENT);
    }

    @Test
    void rejoiningDoesNotSkipTheWait() {
        call(To.NEAR);
        events.publish(new PlayerLeft(new PlayerInfo(ana.player(), "Ana")));
        seconds(1);

        assertThat(call(To.NEAR)).isEqualTo(Answer.TOO_SOON);
    }

    @Test
    void whoGetsItIsRememberedAndTheGroupComesFirst() {
        calls.call(ana.player(), Optional.empty());
        assertThat(display.receivers()).containsExactly(friend.player());

        nextMinute();
        call(To.NEAR);
        nextMinute();
        calls.call(ana.player(), Optional.empty());
        assertThat(display.receivers()).containsExactly(friend.player(), stranger.player(), stranger.player());
    }

    @Test
    void theMarkerFollowsTheCallerForThoseWhoWereCalled() {
        call(To.NEAR);
        ana.head = new Spot("test_space", 1, 2, 3);
        seconds(1);

        assertThat(markers.apply(stranger.player()))
                .extracting(EmergencyCall::at)
                .containsExactly(ana.head);
        assertThat(markers.apply(friend.player())).isEmpty();
    }

    @Test
    void theMarkerEndsWithRescueDeathLeavingOrTime() {
        call(To.NEAR);
        land();
        seconds(1);
        assertThat(markers.apply(stranger.player())).isEmpty();

        drift();
        nextMinute();
        call(To.NEAR);
        ana.dead = true;
        seconds(1);
        ana.dead = false;
        assertThat(markers.apply(stranger.player())).isEmpty();

        nextMinute();
        seconds(1);
        call(To.NEAR);
        events.publish(new PlayerLeft(new PlayerInfo(ana.player(), "Ana")));
        assertThat(markers.apply(stranger.player())).isEmpty();
        seconds(1);
        assertThat(markers.apply(stranger.player())).isEmpty();

        nextMinute();
        seconds(1);
        call(To.NEAR);
        clock.now = clock.now.plusSeconds(599);
        seconds(1);
        assertThat(markers.apply(stranger.player())).hasSize(1);
        clock.now = clock.now.plusSeconds(1);
        seconds(1);
        assertThat(markers.apply(stranger.player())).isEmpty();
    }

    @Test
    void passingOutCallsTheGroupOnceAndNeverStrangers() {
        call(To.NEAR);
        display.received.clear();

        passOut();
        seconds(20);

        assertThat(display.receivers()).containsExactly(friend.player());
        assertThat(display.automatic).containsExactly(ana.player());
    }

    @Test
    void passingOutAgainCallsAgain() {
        passOut();
        settings.speed(Danger.PRESSURE, 0);
        seconds(60);
        passOut();

        assertThat(display.receivers()).containsExactly(friend.player(), friend.player());
    }

    @Test
    void passingOutWithoutAGroupCallsNobody() {
        group = Set.of();

        passOut();

        assertThat(display.received).isEmpty();
        assertThat(display.automatic).isEmpty();
    }

    @Test
    void theAutomaticCallCanBeSwitchedOff() {
        calls.automatic(ana.player(), false);
        passOut();
        assertThat(display.received).isEmpty();

        settings.speed(Danger.PRESSURE, 0);
        seconds(60);
        calls.automatic(ana.player(), true);
        passOut();
        assertThat(display.receivers()).containsExactly(friend.player());
    }

    @Test
    void theCommandReachesEveryCallAndEveryAnswerHasAText() {
        assertThat(space("call near")).isEqualTo("multiversaltale.space.call.sent");
        assertThat(space("call")).isEqualTo("multiversaltale.space.call.too_soon");
        nextMinute();
        assertThat(space("call group")).isEqualTo("multiversaltale.space.call.sent");
        nextMinute();
        group = Set.of();
        assertThat(space("call")).isEqualTo("multiversaltale.space.call.nobody");
        land();
        assertThat(space("call")).isEqualTo("multiversaltale.space.call.not_floating");

        assertThat(space("call auto off")).isEqualTo("multiversaltale.space.call.auto_off");
        assertThat(data.get(ana.player(), "call.auto")).contains("off");
        assertThat(space("call auto on")).isEqualTo("multiversaltale.space.call.auto_on");
        assertThat(data.get(ana.player(), "call.auto")).isEmpty();
    }

    private String space(String action) {
        SpaceCommand command = new SpaceCommand(
                null,
                calls,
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
                return CommandSender.of(new PlayerInfo(ana.player(), "Ana"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of(action);
            }
        };
        return command.execute(context).value().text().orElseThrow();
    }

    private Answer call(To to) {
        return calls.call(ana.player(), Optional.of(to));
    }

    private void nextMinute() {
        clock.now = clock.now.plusSeconds(60);
    }

    private void passOut() {
        settings.speed(Danger.PRESSURE, 1);
        seconds(12);
    }

    private void drift() {
        floater.canFloat = true;
        tick.take(floater, 1 / 30.0);
    }

    private void land() {
        floater.canFloat = false;
        tick.take(floater, 1 / 30.0);
    }

    private void seconds(int count) {
        for (int i = 0; i < count; i++) {
            for (FakeBody body : List.of(ana, friend, stranger)) {
                turns.forEach(turn -> turn.accept(body));
            }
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

    private static final class Display implements CallDisplay {

        private final List<Map.Entry<PlayerId, EmergencyCall>> received = new ArrayList<>();
        private final List<PlayerId> automatic = new ArrayList<>();

        private List<PlayerId> receivers() {
            return received.stream().map(Map.Entry::getKey).toList();
        }

        @Override
        public void received(PlayerId to, EmergencyCall call) {
            received.add(Map.entry(to, call));
        }

        @Override
        public void calledForYou(PlayerId caller) {
            automatic.add(caller);
        }
    }
}
