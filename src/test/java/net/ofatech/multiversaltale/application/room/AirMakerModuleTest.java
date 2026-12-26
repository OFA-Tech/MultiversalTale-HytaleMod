package net.ofatech.multiversaltale.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.RoomEmptied;
import net.ofatech.multiversaltale.domain.event.RoomFilled;
import net.ofatech.multiversaltale.domain.event.RoomOpened;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.AirMakerView;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomState;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerBlocks;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerRules;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerScreen;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerData;
import net.ofatech.multiversaltale.fakes.FakeWorldIds;
import net.ofatech.multiversaltale.fakes.Lang;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The page of an Air Maker, and what its block saves. */
class AirMakerModuleTest {

    private static final String MOON = TestPlaces.MOON;
    private static final Cell MACHINE = new Cell(10, 99, 10);
    private static final Cell SECOND = new Cell(9, 99, 9);
    private static final Cell ROOF = new Cell(10, 102, 10);
    private static final PlayerId STRANGER = PlayerId.of(new UUID(0, 2));

    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeBlocks land = new FakeBlocks();
    private final Rooms rooms = new Rooms(TestPlaces.all(), clock, Runnable::run);
    private final Set<PlayerId> admins = new HashSet<>();
    private final FakeBody body = new FakeBody(new Spot(MOON, 10.5, 100.5, 10.5));
    private final PlayerId owner = body.player();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final Map<Cell, SavedRoom> saved = new HashMap<>();
    private final List<List<Cell>> marks = new ArrayList<>();
    private final Set<PlayerId> marked = new HashSet<>();
    private Map<String, String> language = Lang.read("en-US");
    private Consumer<LivingBody> everySecond;
    private AirMakerRules rules;
    private AirMakerModule module;

    @BeforeEach
    void start() {
        AirMakers makers = new AirMakers(
                rooms,
                (who, node) -> admins.contains(who),
                new FakePlayerData(),
                TestPlaces.all(),
                world -> false,
                new FakeWorldIds(),
                new RecordingLog());
        AirMakerBlocks blocks = new AirMakerBlocks() {
            @Override
            public void connect(AirMakerRules connected) {
                rules = connected;
            }

            @Override
            public void save(String world, Cell machine, SavedRoom room) {
                assertThat(world).isIn(MOON, TestPlaces.GREEN);
                saved.put(machine, room);
            }

            @Override
            public void mark(PlayerId player, String world, List<Cell> way) {
                assertThat(world).isEqualTo(MOON);
                marked.add(player);
                marks.add(way);
            }
        };
        module = new AirMakerModule(
                makers,
                rooms,
                (player, key) -> language.getOrDefault(key, key),
                turn -> everySecond = turn,
                blocks,
                new BlockRules(clock),
                events);
        module.setup(new ModuleContext(null, null, events, null, new RecordingLog()));
        rooms.start(settings, new RecordingLog());
        land.room(new Cell(9, 99, 9), new Cell(11, 101, 11));
        land.set(MACHINE, BlockShape.FULL);
    }

    @Test
    void thePageFollowsTheRoom() {
        place();
        AirMakerScreen page = open(owner);
        assertThat(page.view().state()).isEqualTo("Looking for holes...");
        assertThat(page.view().size()).isEmpty();

        seconds(5);
        assertThat(page.view().state()).startsWith("Filling. Full in ").endsWith(" s.");
        seconds(8);

        AirMakerView full = page.view();
        assertThat(full.state()).isEqualTo("This room holds air.");
        assertThat(full.size()).isEqualTo("27 of 4096 blocks");
        assertThat(full.hasWay()).isFalse();
        assertThat(full.on()).isTrue();
        assertThat(full.maySwitch()).isTrue();
        assertThat(full.on()).isTrue();
        assertThat(full.gone()).isFalse();
    }

    @Test
    void aHoleIsShownWithTheSecondsLeftAndThenWithout() {
        full();
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);

        AirMakerView leaking = open(owner).view();
        assertThat(leaking.state()).matches("The room is open! Air left: \\d+ s\\.");
        assertThat(leaking.hasWay()).isTrue();

        seconds(12);
        AirMakerView open = open(owner).view();
        assertThat(open.state()).isEqualTo("The air gets out. Follow the marks to the hole.");
        assertThat(open.hasWay()).isTrue();
        assertThat(open.size()).isEmpty();
    }

    @Test
    void aRoomOfLandThatIsNotLoadedAndAPlaceWithGoodAirHaveTheirOwnTexts() {
        full();
        rooms.playerAt(owner, new Spot(MOON, 10.5, 100.5, 10.5));
        rules.unload(MOON, MACHINE);
        seconds(2);
        String away = open(owner).view().state();

        rules.placed(TestPlaces.GREEN, MACHINE, Optional.of(owner), false);
        rules.tick(TestPlaces.GREEN, land);
        String good = rules.open(owner, TestPlaces.GREEN, MACHINE).view().state();

        assertThat(away).isEqualTo(language.get("multiversaltale.room.state.not_loaded"));
        assertThat(good).isEqualTo(language.get("multiversaltale.room.state.not_needed"));
        assertThat(away).isNotEqualTo(good).doesNotStartWith("multiversaltale.");
        assertThat(good).doesNotStartWith("multiversaltale.");
    }

    @Test
    void tooBigNamesBothLimits() {
        settings.roomSize = 20;
        settings.roomReach = 33;
        place();
        seconds(3);

        AirMakerView view = open(owner).view();

        assertThat(view.state()).contains("20 blocks").contains("33 blocks");
        assertThat(view.hasWay()).isTrue();
    }

    @Test
    void switchingOffKeepsTheAirAndSaysForHowLong() {
        full();
        AirMakerScreen page = open(owner);

        page.switchTo(false);

        assertThat(page.view().state()).isEqualTo("Switched off. Air left: 5 min.");
        assertThat(page.view().on()).isFalse();
        assertThat(page.view().on()).isFalse();
        seconds(200);
        assertThat(page.view().state()).matches("Switched off\\. Air left: \\d+ s\\.");
        seconds(110);
        assertThat(page.view().state()).isEqualTo("Switched off.");
    }

    @Test
    void aLeakingMachineThatIsOffCanBeSwitchedOn() {
        full();
        AirMakerScreen page = open(owner);
        page.switchTo(false);
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);

        assertThat(page.view().state()).startsWith("The room is open!");
        assertThat(page.view().on()).isFalse();
        assertThat(page.view().on()).isFalse();
    }

    @Test
    void anotherMachineInTheRoomIsNamedAsKeepingTheAir() {
        land.set(SECOND, BlockShape.FULL);
        rules.placed(MOON, SECOND, Optional.of(owner), false);
        full();
        AirMakerScreen page = open(owner);

        page.switchTo(false);
        assertThat(page.view().state()).isEqualTo("Switched off. Another machine keeps the air.");
        seconds(310);
        assertThat(page.view().state()).isEqualTo("Switched off. Another machine keeps the air.");

        rules.open(owner, MOON, SECOND).switchTo(false);
        assertThat(page.view().state()).isEqualTo("Switched off.");
    }

    @Test
    void aMachineInAnotherRoomDoesNotCount() {
        land.room(new Cell(20, 99, 9), new Cell(22, 101, 11));
        rules.placed(MOON, new Cell(21, 99, 10), Optional.of(owner), false);
        full();
        AirMakerScreen page = open(owner);

        page.switchTo(false);

        assertThat(page.view().state()).startsWith("Switched off. Air left:");
    }

    @Test
    void aStrangerReadsAndSeesTheWayButDoesNotSwitch() {
        place();
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);
        AirMakerScreen page = open(STRANGER);

        assertThat(page.view().maySwitch()).isFalse();
        page.switchTo(false);
        assertThat(page.view().on()).isTrue();
        assertThat(page.view().note()).isEqualTo("Only the owner and admins switch an Air Maker.");

        page.showWay();
        assertThat(marked).containsExactly(STRANGER);
    }

    @Test
    void rightsLostWhileThePageIsOpenCount() {
        place();
        admins.add(STRANGER);
        AirMakerScreen page = open(STRANGER);
        assertThat(page.view().maySwitch()).isTrue();

        admins.clear();
        page.switchTo(false);

        assertThat(page.view().on()).isTrue();
        assertThat(page.view().maySwitch()).isFalse();
    }

    @Test
    void theMarksLeadThroughTheRoofAndLastTenSeconds() {
        place();
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);
        AirMakerScreen page = open(owner);

        page.showWay();

        assertThat(marks).hasSize(1);
        assertThat(marks.getFirst()).startsWith(MACHINE).contains(ROOF);
        Cell end = marks.getFirst().getLast();
        assertThat(end.y()).isGreaterThan(ROOF.y());
        assertThat(page.view().note()).matches("The marks end at 10, \\d+, 10\\.");

        seconds(20);
        assertThat(marks).hasSize(10);
    }

    @Test
    void theMarksOfAHoleTooFarAwayDoNotGoUp() {
        settings.roomSize = 20;
        place();
        seconds(3);

        open(owner).showWay();

        assertThat(marks.getFirst()).allSatisfy(cell -> assertThat(cell.y()).isBetween(99, 101));
    }

    @Test
    void theMarksStopWhenTheHoleIsClosed() {
        place();
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);
        open(owner).showWay();

        land.set(ROOF, BlockShape.FULL);
        seconds(7);
        int soFar = marks.size();
        seconds(5);

        assertThat(marks).hasSize(soFar);
        assertThat(soFar).isLessThan(9);
    }

    @Test
    void aMachineThatIsOffDoesNotShowAnOldHole() {
        place();
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);
        AirMakerScreen page = open(owner);
        assertThat(page.view().hasWay()).isTrue();

        page.switchTo(false);
        page.showWay();

        assertThat(page.view().hasWay()).isFalse();
        assertThat(marks).isEmpty();
    }

    @Test
    void aPlayerWhoLeftGetsNoMoreMarksAndNoPage() {
        place();
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);
        AirMakerScreen page = open(owner);
        List<AirMakerView> shown = new ArrayList<>();
        page.showWay();
        page.view();
        page.onChange(shown::add);

        events.publish(new PlayerLeft(new PlayerInfo(owner, "Ana")));
        page.switchTo(false);
        page.switchTo(true);
        seconds(3);
        assertThat(marks).hasSize(1);

        page.switchTo(false);
        seconds(1);
        assertThat(shown).isEmpty();
    }

    @Test
    void withoutAHoleTheButtonShowsNothing() {
        full();

        open(owner).showWay();

        assertThat(marks).isEmpty();
    }

    @Test
    void thePageRedrawsOnlyWhenSomethingIsNew() {
        full();
        AirMakerScreen page = open(owner);
        List<AirMakerView> shown = new ArrayList<>();
        page.view();
        page.onChange(shown::add);

        seconds(5);
        assertThat(shown).isEmpty();
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);
        assertThat(shown).isNotEmpty();

        page.closed();
        int before = shown.size();
        seconds(5);
        assertThat(shown).hasSize(before);
    }

    @Test
    void thePageClosesWhenTheMachineIsGoneOrThePlayerIsElsewhere() {
        full();
        AirMakerScreen page = open(owner);
        List<AirMakerView> shown = new ArrayList<>();
        page.onChange(shown::add);

        body.head = new Spot(TestPlaces.GREEN, 10.5, 100.5, 10.5);
        everySecond.accept(body);
        assertThat(shown.getLast().gone()).isTrue();

        body.head = new Spot(MOON, 10.5, 100.5, 10.5);
        AirMakerScreen again = open(owner);
        assertThat(again.view().gone()).isFalse();
        rules.broken(MOON, MACHINE);
        assertThat(again.view().gone()).isTrue();
    }

    @Test
    void refusalsAreInThePlayersLanguage() {
        language = Lang.read("pt-BR");
        full();

        assertThat(rules.whyNotBreak(MOON, MACHINE, Optional.of(STRANGER)))
                .contains(language.get("multiversaltale.room.givesair"));
        assertThat(rules.whyNotBreak(MOON, MACHINE, Optional.of(owner))).isEmpty();
        assertThat(rules.whyNotBreak(MOON, MACHINE, Optional.empty())).isPresent();
        assertThat(rules.whyNotPlace(owner)).isEmpty();
        for (int i = 0; i < 9; i++) {
            rules.placed(MOON, new Cell(i, 0, 0), Optional.of(owner), false);
        }
        assertThat(rules.whyNotPlace(owner))
                .contains(language.get("multiversaltale.room.toomany").replace("{n}", "10"));
    }

    @Test
    void everyChangeIsSavedWithTheBlock() {
        full();
        assertThat(saved.get(MACHINE)).isEqualTo(new SavedRoom(true, true, Optional.empty()));

        open(owner).switchTo(false);
        seconds(1);

        assertThat(saved.get(MACHINE).on()).isFalse();
        assertThat(saved.get(MACHINE).airEnds()).isPresent();
    }

    @Test
    void otherModsHearWhenARoomFillsOpensAndEmpties() {
        List<DomainEvent> heard = new ArrayList<>();
        events.subscribe(DomainEvent.class, heard::add);

        full();
        assertThat(heard).containsExactly(new RoomFilled(MOON, MACHINE));

        heard.clear();
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);
        assertThat(heard).containsExactly(new RoomOpened(MOON, MACHINE));
        seconds(12);
        assertThat(heard).containsExactly(new RoomOpened(MOON, MACHINE), new RoomEmptied(MOON, MACHINE));
    }

    @Test
    void aBrokenMachineEmptiesItsRoomForOtherModsToo() {
        full();
        List<DomainEvent> heard = new ArrayList<>();
        events.subscribe(DomainEvent.class, heard::add);

        rules.broken(MOON, MACHINE);
        seconds(5);
        assertThat(heard).isEmpty();
        seconds(7);

        assertThat(heard).containsExactly(new RoomEmptied(MOON, MACHINE));
    }

    @Test
    void aRoomThatWasFullBeforeARestartDoesNotFillAgainForOtherMods() {
        List<DomainEvent> heard = new ArrayList<>();
        events.subscribe(DomainEvent.class, heard::add);

        rules.load(MOON, MACHINE, Optional.of(owner), new SavedRoom(true, true, Optional.empty()), false);
        seconds(5);

        assertThat(heard).isEmpty();
    }

    @Test
    void aClosedWorldIsForgotten() {
        full();
        AirMakerScreen page = open(owner);

        rules.closed(MOON);

        assertThat(page.view().state()).isEmpty();
    }

    @Test
    void otherModsAreAskedFromTheStartOn() {
        AirServices others = new AirServices() {
            @Override
            public List<Tightness> holdsAir(String block) {
                return List.of(Tightness.YES);
            }

            @Override
            public Optional<Integer> airLimit(String world, Cell machine) {
                return Optional.of(30);
            }
        };
        module.start(new ModuleContext(
                new Capabilities() {
                    @Override
                    public <T> Optional<T> find(Class<T> capability) {
                        return Stream.of(settings, others)
                                .filter(capability::isInstance)
                                .map(capability::cast)
                                .findFirst();
                    }
                },
                null,
                events,
                null,
                new RecordingLog()));

        rules.placed(MOON, MACHINE, Optional.of(owner), true);
        seconds(13);

        assertThat(rules.tightness("Field", "Field")).isEqualTo(Tightness.BY_SHAPE);
        assertThat(rules.tightnessAsked()).isFalse();
        rules.tick(MOON, land);
        assertThat(rules.tightnessAsked()).isTrue();
        assertThat(rules.tightness("Field", "Field")).isEqualTo(Tightness.YES);
        assertThat(open(owner).view().size()).isEqualTo("27 of 30 blocks");
    }

    @Test
    void switchingOffALeakingRoomDoesNotOpenItAgainForOtherMods() {
        full();
        List<DomainEvent> heard = new ArrayList<>();
        events.subscribe(DomainEvent.class, heard::add);
        land.set(ROOF, BlockShape.EMPTY);
        seconds(3);

        open(owner).switchTo(false);
        seconds(2);

        assertThat(heard).containsExactly(new RoomOpened(MOON, MACHINE));
    }

    @Test
    void aBrokenMachineIsNotSavedAgain() {
        full();
        saved.clear();

        rules.broken(MOON, MACHINE);
        seconds(20);

        assertThat(saved).isEmpty();
    }

    @Test
    void everyTextIsThereInEveryLanguage() {
        Pattern hole = Pattern.compile("\\{\\w+}");
        Map<String, String> english = Lang.read("en-US");
        List<String> keys = english.keySet().stream()
                .filter(key -> key.startsWith("multiversaltale.room."))
                .toList();
        assertThat(keys).hasSizeGreaterThan(15);
        for (String name : Lang.LANGUAGES) {
            Map<String, String> texts = Lang.read(name);
            for (String key : keys) {
                assertThat(texts).as(name).containsKey(key);
                assertThat(hole.matcher(texts.get(key))
                                .results()
                                .map(found -> found.group())
                                .sorted())
                        .as(name + " " + key)
                        .isEqualTo(hole.matcher(english.get(key))
                                .results()
                                .map(found -> found.group())
                                .sorted()
                                .toList());
            }
        }
    }

    private AirMakerScreen open(PlayerId player) {
        return rules.open(player, MOON, MACHINE);
    }

    private void place() {
        rules.placed(MOON, MACHINE, Optional.of(owner), false);
    }

    private void full() {
        place();
        seconds(13);
    }

    private void seconds(int seconds) {
        for (int tick = 1; tick <= seconds * 20; tick++) {
            clock.now = clock.now.plusMillis(50);
            rules.tick(MOON, land);
            if (tick % 20 == 0) {
                everySecond.accept(body);
            }
        }
    }

    @Test
    void everyStateOfARoomHasItsTextInEveryLanguage() {
        for (String code : List.of("en-US", "es-ES", "pt-BR")) {
            for (RoomState state : RoomState.values()) {
                assertThat(Lang.read(code))
                        .containsKey(
                                "multiversaltale.room.state." + state.name().toLowerCase(Locale.ROOT));
            }
        }
    }
}
