package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.danger.SuitKind;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus.Note;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.SuitDisplay;
import net.ofatech.multiversaltale.domain.ports.game.Thrusters;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.SuitTables;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SuitModuleTest {

    private static final Spot IN_SPACE = new Spot("test_space", 0, 0, 0);
    private static final Spot AT_HOME = new Spot("default", 0, 0, 0);
    private static final Vec EAST = new Vec(1, 0, 0);

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeClock clock = new FakeClock();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeBody body = new FakeBody(IN_SPACE);
    private final FakeFloatingBody floater = new FakeFloatingBody(body.player());
    private final Display display = new Display();
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private Floating.Turn tick;
    private Rooms rooms;
    private Consumer<Thrusters.Press> press;
    private final List<String> tabled = new ArrayList<>();

    @BeforeEach
    void start() {
        Places places = Places.withoutOwners(() ->
                new PlaceCatalog(List.of(space(), sheet("test:moon", false, List.of())), List.of()));
        rooms = new Rooms(places, clock, Runnable::run);
        rooms.start(settings, new RecordingLog());
        PlaceAir air = new PlaceAir(places, rooms, new Arrivals(clock, java.time.Duration.ZERO));
        PlaceExposure exposure = new PlaceExposure(places, air);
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
                new OpenBodies(
                        places,
                        new PlaceWorlds(
                                places, sheet -> CompletableFuture.completedFuture(null), new RecordingLog(), clock),
                        (who, node) -> true),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        SuitModule suits = new SuitModule(
                exposure,
                air,
                turns::add,
                action -> press = action,
                drifting,
                dangers,
                clock,
                new net.ofatech.multiversaltale.domain.model.danger.SuitKinds(new RecordingLog()));
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(PlaceSettings.class, settings);
        offered.put(SuitDisplay.class, display);
        offered.put(SuitTables.class, (SuitTables) () -> new EntryTable<SuitKind>() {
            @Override
            public Subscription put(String modId, int priority, SuitKind kind) {
                tabled.add(modId + " " + kind.item());
                return () -> {};
            }

            @Override
            public Collection<SuitKind> all() {
                return List.of();
            }
        });
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, null);
        List.of(dangers, drifting, suits).forEach(module -> {
            module.setup(context);
            module.start(context);
        });
        settings.speed(Danger.AIR, 1);
        settings.speed(Danger.PRESSURE, 1);
        body.suit = Optional.of(Suit.basic(Suit.BASIC_GAS));
    }

    @Test
    void theSuitsAreInTheTableAdminsSee() {
        assertThat(tabled).containsExactly("multiversaltale MT_Space_Suit");
    }

    @Test
    void breathingInSpaceUsesGasAndKeepsThePlayerSafe() {
        seconds(60);

        assertThat(gas()).isEqualTo(540);
        assertThat(body.harm).isEmpty();
        assertThat(body.afflictions).isEmpty();
    }

    @Test
    void withoutGasTheDangersStart() {
        gas(5);

        seconds(20);

        assertThat(gas()).isZero();
        assertThat(body.harm).containsKey(Danger.PRESSURE);
    }

    @Test
    void theGameIsAskedAboutBreathAgainWhenTheGasRunsOutOrTheSuitComesOff() {
        gas(2);
        seconds(1);
        int before = body.askedAgain;
        seconds(1);
        assertThat(body.askedAgain).isEqualTo(before + 1);

        gas(100);
        seconds(1);
        body.suit = Optional.empty();
        seconds(1);
        assertThat(body.askedAgain).isEqualTo(before + 3);

        seconds(5);
        assertThat(body.askedAgain).isEqualTo(before + 3);
    }

    @Test
    void nobodyUsesGasWhileTheDangersAreOffOrTheyCannotBeHurt() {
        gas(300);
        body.canBeHurt = false;
        seconds(5);
        assertThat(gas()).isEqualTo(300);

        body.canBeHurt = true;
        settings.speed(Danger.AIR, 0);
        settings.speed(Danger.PRESSURE, 0);
        seconds(5);
        assertThat(gas()).isEqualTo(300);
    }

    @Test
    void theSuitFillsInAnOrdinaryWorldAndThenIsLeftAlone() {
        gas(0);
        body.head = AT_HOME;

        seconds(59);
        assertThat(gas()).isEqualTo(590);
        seconds(5);
        assertThat(gas()).isEqualTo(Suit.BASIC_GAS);

        int writes = body.gasWrites;
        seconds(5);
        assertThat(body.gasWrites).isEqualTo(writes);
    }

    @Test
    void theSuitDoesNotFillUnderWater() {
        gas(0);
        body.head = AT_HOME;
        body.headInAir = false;

        seconds(5);

        assertThat(gas()).isZero();
    }

    @Test
    void aPushChangesTheSpeedAndCostsGas() {
        floating();

        push(EAST);

        assertThat(floater.moving).isEqualTo(new Vec(0.5, 0, 0));
        assertThat(gas()).isEqualTo(590);
    }

    @Test
    void brakingAtRestCostsNothing() {
        floating();
        push(EAST);
        brake();
        assertThat(floater.moving).isEqualTo(Vec.ZERO);
        assertThat(gas()).isEqualTo(580);

        brake();

        assertThat(gas()).isEqualTo(580);
    }

    @Test
    void pushingAtTopSpeedCostsNothing() {
        floater.ownSpeed = new Vec(20, 0, 0);
        floating();

        push(EAST);

        assertThat(gas()).isEqualTo(600);
    }

    @Test
    void aPushThatCannotWorkSaysWhy() {
        push(EAST);
        assertThat(display.refusals).containsExactly(SuitDisplay.Refusal.NOT_FLOATING);

        floating();
        gas(9);
        push(EAST);
        body.suit = Optional.empty();
        push(EAST);

        assertThat(display.refusals)
                .containsExactly(
                        SuitDisplay.Refusal.NOT_FLOATING, SuitDisplay.Refusal.NO_GAS, SuitDisplay.Refusal.NO_SUIT);
        assertThat(floater.moving).isEqualTo(Vec.ZERO);
    }

    @Test
    void aSuitWithoutThrustersIsNotPushedAndSpendsNoGas() {
        floating();
        body.suit = Optional.of(new Suit(Suit.basic(600).covers(), 600, 600, false));

        push(EAST);
        brake();

        assertThat(floater.moving).isEqualTo(Vec.ZERO);
        assertThat(gas()).isEqualTo(600);
        assertThat(display.refusals)
                .containsExactly(SuitDisplay.Refusal.NO_THRUSTERS, SuitDisplay.Refusal.NO_THRUSTERS);
    }

    @Test
    void nobodyPushesWhilePassedOut() {
        floating();
        gas(0);
        seconds(10);
        gas(600);

        push(EAST);

        assertThat(gas()).isEqualTo(600);
        assertThat(floater.moving).isEqualTo(Vec.ZERO);
    }

    @Test
    void spendingTheGasForTheWayBackAsksFirstAndThenObeys() {
        leaveABlock();
        gas(15);

        push(EAST);
        assertThat(gas()).isEqualTo(15);
        assertThat(display.last().note()).isEqualTo(Note.ASKS_AGAIN);
        seconds(1);
        assertThat(display.last().note()).isEqualTo(Note.ASKS_AGAIN);

        clock.now = clock.now.plusSeconds(1);
        push(EAST);
        assertThat(gas()).isEqualTo(4);
        assertThat(floater.moving).isEqualTo(new Vec(0.5, 0, 0));
        assertThat(display.last().note()).isEqualTo(Note.CANNOT_RETURN);
    }

    /** Breathing makes the way back impossible in the meantime, and even then holding is not an answer. */
    @Test
    void holdingTheButtonIsNotAnAnswer() {
        leaveABlock();
        floater.position = new Vec(0, 0, 12);
        ticks(1);
        gas(45);

        for (int second = 0; second < 3; second++) {
            for (int i = 0; i < 4; i++) {
                push(EAST);
                clock.now = clock.now.plusMillis(250);
            }
            seconds(1);
        }
        assertThat(gas()).isEqualTo(42);
        assertThat(floater.moving).isEqualTo(Vec.ZERO);
        assertThat(display.last().note()).isEqualTo(Note.ASKS_AGAIN);

        clock.now = clock.now.plusMillis(750);
        push(EAST);
        assertThat(gas()).isEqualTo(32);
    }

    @Test
    void theQuestionIsForgottenAfterAWhile() {
        leaveABlock();
        gas(15);
        push(EAST);
        clock.now = clock.now.plusSeconds(6);

        push(EAST);

        assertThat(gas()).isEqualTo(15);
    }

    @Test
    void showsGasSpeedAndTheDistanceToTheLastFoothold() {
        floating();
        seconds(1);
        assertThat(display.last()).isEqualTo(new SuitStatus(Note.NONE, 99, OptionalDouble.of(0), OptionalInt.empty()));

        leaveABlock();
        floater.position = new Vec(0, 0, 12);
        ticks(1);
        gas(151);
        seconds(1);
        assertThat(display.last()).isEqualTo(new SuitStatus(Note.LOW, 25, OptionalDouble.of(0), OptionalInt.of(12)));
    }

    @Test
    void warnsAtTenPercentWhereNobodyFloats() {
        gas(61);

        seconds(1);

        assertThat(display.last())
                .isEqualTo(new SuitStatus(Note.VERY_LOW, 10, OptionalDouble.empty(), OptionalInt.empty()));
    }

    @Test
    void theDisplayGoesAwayInASafePlaceAndComesBackAfterRejoining() {
        seconds(1);
        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
        int before = display.shown.size();
        gas(600);
        seconds(1);
        assertThat(display.shown).hasSize(before + 1);

        body.head = AT_HOME;
        seconds(3);
        assertThat(display.hidden).isEqualTo(1);
    }

    private void floating() {
        ticks(1);
    }

    private void leaveABlock() {
        floater.canFloat = false;
        floater.standing = true;
        ticks(1);
        floater.canFloat = true;
        floater.standing = false;
        ticks(1);
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            tick.take(floater, 1 / 30.0);
        }
    }

    private void seconds(int count) {
        for (int i = 0; i < count; i++) {
            turns.forEach(turn -> turn.accept(body));
        }
    }

    private void push(Vec look) {
        press(look, false);
    }

    private void brake() {
        press(EAST, true);
    }

    private void press(Vec look, boolean brake) {
        press.accept(new Thrusters.Press() {
            @Override
            public PlayerId player() {
                return body.player();
            }

            @Override
            public Optional<Suit> suit() {
                return body.suit();
            }

            @Override
            public void keepGas(double seconds) {
                body.keepGas(seconds);
            }

            @Override
            public Vec look() {
                return look;
            }

            @Override
            public boolean brake() {
                return brake;
            }
        });
        ticks(1);
    }

    private double gas() {
        return body.suit.orElseThrow().gas();
    }

    private void gas(double seconds) {
        body.suit = Optional.of(Suit.basic(seconds));
    }

    private static PlaceSheet space() {
        return sheet("test:space", true, List.of(new Body("test:moon", new Vec(10_000, 0, 0), 64)));
    }

    private void standAndDriftBehindTheMoon() {
        leaveABlock();
        floater.position = new Vec(20_000, 0, 0);
        ticks(31);
        seconds(1);
    }

    private static PlaceSheet sheet(String id, boolean floating, List<Body> bodies) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                id,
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
                floating,
                bodies);
    }

    private static final class Display implements SuitDisplay {

        private final List<SuitStatus> shown = new ArrayList<>();
        private final List<Refusal> refusals = new ArrayList<>();
        private int hidden;

        private SuitStatus last() {
            return shown.getLast();
        }

        @Override
        public void show(PlayerId player, SuitStatus status) {
            shown.add(status);
        }

        @Override
        public void refuse(PlayerId player, Refusal why) {
            refusals.add(why);
        }

        @Override
        public void hide(PlayerId player) {
            hidden++;
        }
    }

    @Test
    void withABodyInTheWayBackAPushIsNotAskedAboutTwice() {
        floater.position = new Vec(9_900, 0, 0);
        leaveABlock();
        floater.position = new Vec(10_100, 0, 0);
        ticks(1);
        gas(190);

        push(EAST);

        assertThat(floater.moving).isEqualTo(new Vec(0.5, 0, 0));
    }

    @Test
    void aBodyBetweenThemAndTheWayBackIsNamed() {
        standAndDriftBehindTheMoon();

        assertThat(display.last().note()).isEqualTo(Note.IN_THE_WAY);
        assertThat(display.last().inTheWay()).contains("name");
    }

    @Test
    void inAFullRoomInSpaceTheSuitFillsAndNoGasIsUsed() {
        var room = new PlaceAirTest.OneBlockRoom();
        rooms.load("test_space", new Cell(0, 100, 0), SavedRoom.NEW, false);
        for (int tick = 0; tick < 240; tick++) {
            clock.now = clock.now.plusMillis(50);
            rooms.tick("test_space", room);
        }
        body.head = new Spot("test_space", 0.5, 100.5, 0.5);
        gas(300);

        seconds(20);

        assertThat(gas()).isGreaterThan(300);
        assertThat(body.harm).isEmpty();
    }
}
