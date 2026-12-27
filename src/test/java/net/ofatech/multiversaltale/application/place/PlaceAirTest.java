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
import net.ofatech.multiversaltale.application.room.RoomModule;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Exposure;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.RoomWarnings;
import net.ofatech.multiversaltale.domain.ports.place.DangerTables;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What a room changes for the player in it: the question about air, the dangers, the suit and the warnings. */
class PlaceAirTest {

    private static final Spot INSIDE = new Spot(TestPlaces.MOON, 0.5, 100.5, 0.5);
    private static final Spot OUTSIDE = new Spot(TestPlaces.MOON, 50.5, 100.5, 0.5);
    private static final Cell MACHINE = new Cell(0, 100, 0);

    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final OneBlockRoom blocks = new OneBlockRoom();
    private final Places places = TestPlaces.all();
    private final Rooms rooms = new Rooms(places, clock, Runnable::run);
    private final Arrivals arrivals = new Arrivals(clock);
    private final PlaceAir air = new PlaceAir(places, rooms, arrivals);
    private final PlaceExposure exposure = new PlaceExposure(places, air);
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeBody body = new FakeBody(OUTSIDE);
    private final List<String> warnings = new ArrayList<>();
    private Consumer<LivingBody> turn = ignored -> {};

    @BeforeEach
    void start() {
        RoomModule module = new RoomModule(rooms, air, arrivals, everySecond -> turn = everySecond);
        Map<Class<?>, Object> offered = Map.of(PlaceSettings.class, settings, RoomWarnings.class, new Warnings());
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, new RecordingLog());
        module.setup(context);
        module.start(context);
        for (Danger danger : Danger.OURS) {
            settings.speed(danger, 1);
        }
    }

    @Test
    void forTenSecondsAfterArrivingTheAirIsUnknown() {
        assertThat(airAt(OUTSIDE)).isEqualTo(Air.UNKNOWN);
        seconds(9);
        assertThat(airAt(OUTSIDE)).isEqualTo(Air.UNKNOWN);
        assertThat(strengths())
                .containsEntry(Danger.AIR, 0.0)
                .containsEntry(Danger.PRESSURE, 0.0)
                .containsEntry(Danger.COLD, 0.0)
                .containsEntry(Danger.HEAT, 0.0);
        assertThat(air.fillsSuits(body.player(), OUTSIDE)).isFalse();
        assertThat(exposure.needsGas(body.player(), OUTSIDE, settings)).isFalse();

        seconds(2);
        assertThat(airAt(OUTSIDE)).isEqualTo(Air.NOT_BREATHABLE);
        assertThat(strengths()).containsEntry(Danger.AIR, 1.0).containsEntry(Danger.PRESSURE, 1.0);
        assertThat(exposure.needsGas(body.player(), OUTSIDE, settings)).isTrue();
    }

    @Test
    void theTenSecondsStartAgainInAnotherPlaceAndAfterComingBackToTheServer() {
        settle();
        assertThat(airAt(OUTSIDE)).isEqualTo(Air.NOT_BREATHABLE);

        body.head = new Spot("default", 0, 0, 0);
        seconds(1);
        body.head = OUTSIDE;
        assertThat(airAt(OUTSIDE)).isEqualTo(Air.UNKNOWN);

        settle();
        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
        assertThat(airAt(OUTSIDE)).isEqualTo(Air.UNKNOWN);
    }

    @Test
    void aTurnThatRunsLateAfterLeavingDoesNotCostTheTenSeconds() {
        settle();
        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
        turn.accept(body);

        clock.now = clock.now.plusSeconds(60);

        assertThat(airAt(OUTSIDE)).isEqualTo(Air.UNKNOWN);
    }

    @Test
    void goodAirIsGoodFromTheFirstMoment() {
        assertThat(airAt(new Spot(TestPlaces.GREEN, 0, 0, 0))).isEqualTo(Air.BREATHABLE);
        assertThat(air.fillsSuits(body.player(), new Spot("default", 0, 0, 0))).isTrue();
    }

    @Test
    void aFullRoomEndsEveryDangerExceptRadiationAndFillsSuits() {
        body.head = INSIDE;
        settle();
        double radiation = strengths().get(Danger.RADIATION);
        assertThat(radiation).isPositive();

        fullRoom();

        assertThat(airAt(INSIDE)).isEqualTo(Air.BREATHABLE);
        assertThat(strengths())
                .containsEntry(Danger.AIR, 0.0)
                .containsEntry(Danger.PRESSURE, 0.0)
                .containsEntry(Danger.COLD, 0.0)
                .containsEntry(Danger.HEAT, 0.0)
                .containsEntry(Danger.RADIATION, radiation);
        assertThat(air.fillsSuits(body.player(), INSIDE)).isTrue();
        assertThat(exposure.needsGas(body.player(), INSIDE, settings)).isFalse();
    }

    @Test
    void aFullRoomKeepsOutAnAddonsDangerOnlyIfRoomsStopIt() {
        Addons addons = addons();
        body.head = INSIDE;
        fullRoom();

        addons.turns(11);

        assertThat(body.harm).containsOnlyKeys(addons.noise());
    }

    @Test
    void justAfterArrivingAnAddonsDangerThatRoomsStopDoesNotFill() {
        Addons addons = addons();
        body.head = INSIDE;

        addons.turns(8);

        assertThat(addons.warned()).contains(addons.noise()).doesNotContain(addons.smoke());
        addons.turns(20);
        assertThat(body.harm).containsKeys(addons.smoke(), addons.noise());
    }

    @Test
    void whileARoomIsNotSearchedYetAnAddonsDangerThatRoomsStopDoesNotFill() {
        body.head = INSIDE;
        settle();
        rooms.load(TestPlaces.MOON, MACHINE, new SavedRoom(true, true, Optional.empty()), false);
        Addons addons = addons();

        addons.turns(11);

        assertThat(body.harm).containsOnlyKeys(addons.noise());
    }

    @Test
    void whereTheAirIsGoodArrivingKeepsNoAddonsDangerOut() {
        for (Spot spot : List.of(new Spot(TestPlaces.GREEN, 0, 0, 0), new Spot("default", 0, 0, 0))) {
            Addons addons = addons();
            body.head = spot;
            body.harm.clear();

            addons.turns(11);

            assertThat(body.harm).as(spot.world()).containsKeys(addons.smoke(), addons.noise());
        }
    }

    private record Addons(Danger smoke, Danger noise, List<Danger> warned, Consumer<LivingBody> turn, LivingBody body) {

        void turns(int count) {
            for (int second = 0; second < count; second++) {
                turn.accept(body);
            }
        }
    }

    /** Two dangers of another mod, both at full strength everywhere: rooms stop smoke and not noise. */
    private Addons addons() {
        Dangers registry = new Dangers(new RecordingLog());
        Danger smoke = addon("mymod:smoke", true);
        Danger noise = addon("mymod:noise", false);
        registry.register("mymod", 0, smoke);
        registry.register("mymod", 0, noise);
        List<Consumer<LivingBody>> turns = new ArrayList<>();
        DangerModule module = new DangerModule(
                exposure,
                turns::add,
                registry,
                NoZones.make(),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        DangerSources everywhere = (danger, player, spot) -> List.of(1.0);
        EntryTable<Danger> table = AddonDangerTest.table(new HashMap<>());
        List<Danger> warned = new ArrayList<>();
        DangerWarnings record = (player, danger, stage) -> warned.add(danger);
        Map<Class<?>, Object> offered = Map.of(
                PlaceSettings.class, settings,
                DangerWarnings.class, record,
                DangerSources.class, everywhere,
                DangerTables.class, (DangerTables) () -> table);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, new RecordingLog());
        module.setup(context);
        module.start(context);
        for (Danger danger : Danger.OURS) {
            settings.speed(danger, 0);
        }
        settings.speed(smoke, 1);
        settings.speed(noise, 1);
        Consumer<LivingBody> aSecond = turned -> {
            clock.now = clock.now.plusSeconds(1);
            turns.getFirst().accept(turned);
        };
        return new Addons(smoke, noise, warned, aSecond, body);
    }

    @Test
    void withOnlyThePressureDangerOnASuitIsNeededOutsideAndNotInAFullRoom() {
        settings.speed(Danger.AIR, 0);
        body.head = INSIDE;
        settle();
        fullRoom();

        assertThat(exposure.needsGas(body.player(), OUTSIDE, settings)).isTrue();
        assertThat(exposure.needsGas(body.player(), INSIDE, settings)).isFalse();
    }

    @Test
    void outsideTheRoomNothingChanges() {
        settle();
        fullRoom();

        assertThat(airAt(OUTSIDE)).isEqualTo(Air.NOT_BREATHABLE);
        assertThat(strengths()).containsEntry(Danger.AIR, 1.0).containsEntry(Danger.PRESSURE, 1.0);
    }

    @Test
    void aRoomThatWasFullBeforeTheRestartIsUnknownUntilItIsSearched() {
        body.head = INSIDE;
        settle();
        assertThat(airAt(INSIDE)).isEqualTo(Air.NOT_BREATHABLE);

        rooms.load(TestPlaces.MOON, MACHINE, new SavedRoom(true, true, Optional.empty()), false);

        assertThat(airAt(INSIDE)).isEqualTo(Air.UNKNOWN);
        assertThat(exposure.needsGas(body.player(), INSIDE, settings)).isFalse();
    }

    @Test
    void theGameIsAskedAgainWhenTheAirChangesAroundSomeoneWhoStandsStill() {
        body.head = INSIDE;
        seconds(1);
        int before = body.askedAgain;
        seconds(8);
        assertThat(body.askedAgain).isEqualTo(before);

        seconds(3);
        assertThat(body.askedAgain).as("the ten seconds are over").isEqualTo(before + 1);

        fullRoom();
        assertThat(body.askedAgain).as("the room is full").isEqualTo(before + 2);
        seconds(10);
        assertThat(body.askedAgain).isEqualTo(before + 2);
    }

    @Test
    void everyoneInsideIsToldThatTheRoomIsOpenAndWhenItIsSafeAgain() {
        body.head = INSIDE;
        fullRoom();
        assertThat(warnings).isEmpty();

        blocks.open(true);
        seconds(3);
        assertThat(warnings).isNotEmpty().allMatch(warning -> warning.startsWith("open "));

        blocks.open(false);
        seconds(3);
        assertThat(warnings).last().isEqualTo("hide");
        warnings.clear();
        seconds(5);
        assertThat(warnings).isEmpty();
    }

    @Test
    void whoeverIsOutsideIsNotWarned() {
        fullRoom();
        assertThat(rooms.around(INSIDE).name()).isEqualTo("FULL");

        blocks.open(true);
        seconds(20);

        assertThat(warnings).isEmpty();
    }

    @Test
    void aMachineThatIsOffWarnsOnlyInItsLastTenSeconds() {
        body.head = INSIDE;
        fullRoom();
        rooms.switchTo(TestPlaces.MOON, MACHINE, false);

        seconds(285);
        assertThat(warnings).isEmpty();
        seconds(10);
        assertThat(warnings).isNotEmpty().allMatch(warning -> warning.startsWith("off "));
        seconds(10);
        assertThat(warnings).last().isEqualTo("hide");
    }

    private static Danger addon(String id, boolean stoppedByRooms) {
        return new Danger(
                id,
                "Addon",
                10,
                0,
                0.1,
                Optional.empty(),
                Optional.empty(),
                false,
                stoppedByRooms,
                new Danger.Texts("a", Optional.empty(), "b", Optional.of("c")));
    }

    private Map<Danger, Double> strengths() {
        Exposure here = exposure.of(body);
        Map<Danger, Double> strengths = new HashMap<>();
        for (Danger danger : Danger.OURS) {
            strengths.put(danger, here.strength(danger));
        }
        return strengths;
    }

    private Air airAt(Spot spot) {
        return air.around(body.player(), spot).air();
    }

    /** Long enough for the time after arriving to be over. */
    private void settle() {
        seconds(12);
    }

    private void fullRoom() {
        rooms.load(TestPlaces.MOON, MACHINE, SavedRoom.NEW, false);
        seconds(12);
    }

    private void seconds(int seconds) {
        for (int second = 0; second < seconds; second++) {
            for (int tick = 0; tick < 20; tick++) {
                clock.now = clock.now.plusMillis(50);
                rooms.tick(TestPlaces.MOON, blocks);
            }
            turn.accept(body);
        }
    }

    private final class Warnings implements RoomWarnings {

        @Override
        public void show(PlayerId player, RoomEnd end) {
            warnings.add((end.open() ? "open " : "off ") + end.secondsLeft());
        }

        @Override
        public void hide(PlayerId player) {
            warnings.add("hide");
        }
    }

    /** Solid ground with one free block in it, which can be opened to the sky. */
    static final class OneBlockRoom implements AirBlocks {

        private boolean open;
        private int changes;
        boolean failRead;

        void open(boolean now) {
            open = now;
            changes++;
        }

        @Override
        public int rules() {
            return 0;
        }

        @Override
        public int changes(Area area) {
            if (failRead) {
                throw new IllegalStateException("room read");
            }
            return changes;
        }

        @Override
        public BlockShape shape(Cell cell) {
            return cell.equals(MACHINE) || cell.x() > 40 ? BlockShape.EMPTY : BlockShape.FULL;
        }

        @Override
        public boolean openToSky(Cell cell) {
            return open;
        }
    }

    @Test
    void aFullRoomHasTheAirOfTheEarthAtTheGround() {
        fullRoom();

        var inside = air.around(body.player(), INSIDE);

        assertThat(inside.pressure())
                .isInstanceOfSatisfying(
                        Fact.Known.class, known -> assertThat(known.value()).isEqualTo(101_325.0));
        assertThat(inside.air()).isEqualTo(Air.BREATHABLE);
    }
}
