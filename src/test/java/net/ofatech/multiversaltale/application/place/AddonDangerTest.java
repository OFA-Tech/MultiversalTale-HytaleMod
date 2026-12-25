package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.place.DangerTables;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class AddonDangerTest {

    private static final Spot HOME = new Spot("default", 0, 0, 0);
    private static final Danger TOXIN = danger("mymod:toxin");

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final List<String> warnings = new ArrayList<>();
    private final RecordingLog log = new RecordingLog();
    private final FakeBody body = new FakeBody(HOME);
    private final Map<String, Danger> shared = new LinkedHashMap<>();
    private final List<Double> answers = new ArrayList<>();
    private final Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(), List.of()));
    private final Dangers registry = new Dangers(log);
    private final DomainEventBus events = new DomainEventBus(log);
    private Consumer<LivingBody> turn;
    private final DangerModule module = new DangerModule(
            new PlaceExposure(
                    places,
                    new PlaceAir(
                            places,
                            new Rooms(places, new FakeClock()),
                            new Arrivals(new FakeClock(), java.time.Duration.ZERO))),
            everySecond -> turn = everySecond,
            registry,
            NoZones.make(),
            events);

    @Test
    void noOtherModAddsADangerUnderOurId() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> registry.register(
                        "multiversaltale", 0, net.ofatech.multiversaltale.domain.model.danger.Danger.AIR))
                .hasMessage("the mod id multiversaltale is ours");
    }

    @Test
    void anAddonsDangerHarmsAsStrongAsItsSourcesSay() {
        registry.register("mymod", 0, TOXIN);
        settings.speed(TOXIN, 1);
        answers.add(0.25);
        answers.add(0.25);
        start();

        seconds(30);

        assertThat(body.harm.get(TOXIN)).isCloseTo(0.1 * 0.5 * 10, within(1e-6));
        assertThat(body.afflictions).containsExactly(Affliction.SLOWED);
        assertThat(warnings).containsExactly("mymod:toxin FIRST_SIGN", "mymod:toxin HARM");
    }

    @Test
    void sourcesAreAddedUpToOneAndBadAnswersCountAsNothing() {
        registry.register("mymod", 0, TOXIN);
        settings.speed(TOXIN, 1);
        answers.addAll(List.of(Double.NaN, -5.0, 0.8, 0.8));
        start();

        seconds(11);

        assertThat(body.harm.get(TOXIN)).isCloseTo(0.1, within(1e-6));
        assertThat(log.lines)
                .filteredOn(line -> line.startsWith("WARN"))
                .singleElement()
                .asString()
                .contains("mymod:toxin");
    }

    @Test
    void sourcesAlsoMakeOneOfOursStronger() {
        settings.speed(Danger.RADIATION, 1);
        answers.add(1.0);
        start();

        seconds(600);

        assertThat(body.afflictions).containsExactly(Affliction.NOT_HEALING);
    }

    @Test
    void aDangerThatIsSwitchedOffDoesNothing() {
        registry.register("mymod", 0, TOXIN);
        answers.add(1.0);
        start();

        seconds(60);

        assertThat(body.harm).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @Test
    void takingADangerOutEndsItsWarningAndEffectAtOnceAndNothingElse() {
        Subscription added = registry.register("mymod", 0, TOXIN);
        settings.speed(TOXIN, 1);
        settings.speed(Danger.RADIATION, 1);
        answers.add(1.0);
        start();
        seconds(600);
        warnings.clear();
        List<String> ended = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerEnded.class, e -> ended.add(e.danger()));

        added.close();
        body.harm.clear();
        seconds(1);

        assertThat(warnings).containsExactly("mymod:toxin NONE");
        assertThat(ended).containsExactly("mymod:toxin");
        assertThat(body.afflictions).containsExactly(Affliction.NOT_HEALING);
        assertThat(body.harm).isEmpty();
    }

    @Test
    void everyDangerGetsASwitchWhetherItCameBeforeOrAfterTheStart() {
        registry.register("mymod", 0, TOXIN);
        start();
        registry.register("other", 0, danger("other:spores"));

        assertThat(settings.offered).contains(TOXIN, danger("other:spores"));
    }

    @Test
    void oursGoThroughTheSharedTableToo() {
        start();

        assertThat(shared.keySet())
                .containsExactlyInAnyOrderElementsOf(
                        Danger.OURS.stream().map(Danger::id).toList());
    }

    @Test
    void aSecondIdWithTheSameSettingIsRefusedWithTheReason() {
        registry.register("a", 0, danger("a.b:c"));

        assertThatThrownBy(() -> registry.register("a", 0, danger("a:b.c")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("a.b:c")
                .hasMessageContaining("a.b.c-danger");
        registry.register("other", 1, danger("a.b:c"));
    }

    @Test
    void anInfiniteAnswerCountsAsNothing() {
        registry.register("mymod", 0, TOXIN);
        settings.speed(TOXIN, 1);
        answers.add(Double.POSITIVE_INFINITY);
        start();

        seconds(30);

        assertThat(body.harm).isEmpty();
    }

    @Test
    void anIdThatGivesASettingControlCoreRefusesIsRefusedBeforeAnythingChanges() {
        start();
        List<String> ids = List.of("_mod:x", "-mod:x", ".mod:x", "mod:" + "x".repeat(112));

        for (String id : ids) {
            assertThatThrownBy(() -> registry.register("mymod", 0, danger(id)))
                    .as(id)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("setting");
        }

        assertThat(shared.keySet()).noneMatch(ids::contains);
        assertThat(settings.offered).extracting(Danger::id).noneMatch(ids::contains);
        // The longest that still fits, with "-speed", into 128 characters.
        registry.register("mymod", 0, danger("mod:" + "x".repeat(111)));
    }

    @Test
    void aDangerWhoseSettingFailsAfterTheStartIsTakenOutAgain() {
        start();
        settings.broken.add("mymod:toxin");

        assertThatThrownBy(() -> registry.register("mymod", 0, TOXIN)).isInstanceOf(IllegalStateException.class);

        assertThat(shared).doesNotContainKey("mymod:toxin");
        settings.speed(Danger.RADIATION, 1);
        answers.add(1.0);
        seconds(600);
        assertThat(body.afflictions).containsExactly(Affliction.NOT_HEALING);
        settings.broken.clear();
        registry.register("mymod", 0, TOXIN);
        assertThat(shared).containsKey("mymod:toxin");

        settings.broken.add("a.b:c");
        assertThatThrownBy(() -> registry.register("a", 0, danger("a.b:c"))).isInstanceOf(IllegalStateException.class);
        registry.register("a", 0, danger("a:b.c"));
    }

    @Test
    void aDangerWhoseSettingFailsAtTheStartCostsOnlyItself() {
        registry.register("mymod", 0, TOXIN);
        registry.register("other", 0, danger("other:spores"));
        settings.broken.add("mymod:toxin");

        start();
        settings.speed(Danger.RADIATION, 1);
        answers.add(1.0);
        seconds(600);

        assertThat(settings.offered).contains(Danger.RADIATION, danger("other:spores"));
        assertThat(body.afflictions).containsExactly(Affliction.NOT_HEALING);
        assertThat(log.lines).anyMatch(line -> line.startsWith("ERROR") && line.contains("mymod:toxin"));
        settings.broken.clear();
        registry.register("mymod", 0, TOXIN);
        assertThat(registry.all()).contains(TOXIN);
    }

    @Test
    void ourPrefixIsRefusedToOtherModsWhateverTheirNameAndPriority() {
        for (String id : List.of("multiversaltale:pressure", "multiversaltale:new")) {
            assertThatThrownBy(() -> registry.register("aaa", 100, danger(id)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("multiversaltale:");
        }
    }

    @Test
    void oursAlwaysWinsOverWhatIsPutStraightIntoTheTable() {
        Danger soft = danger(Danger.RADIATION.id());
        start();

        shared.put(soft.id(), soft);

        assertThat(registry.all())
                .filteredOn(danger -> danger.id().equals(soft.id()))
                .singleElement()
                .isSameAs(Danger.RADIATION);
        registry.all();
        assertThat(log.lines).filteredOn(line -> line.contains(soft.id())).hasSize(1);
    }

    @Test
    void anEntryThatRegisterWouldRefuseIsLeftOutWithOneLine() {
        Danger tooLong = danger("mod:" + "x".repeat(200));
        start();
        shared.put(tooLong.id(), tooLong);
        shared.put("a.b:c", danger("a.b:c"));
        shared.put("a:b.c", danger("a:b.c"));

        registry.all();

        assertThat(registry.all()).extracting(Danger::id).contains("a.b:c").doesNotContain(tooLong.id(), "a:b.c");
        assertThat(log.lines).filteredOn(line -> line.contains(tooLong.id())).hasSize(1);
        assertThat(log.lines).filteredOn(line -> line.contains("a:b.c")).hasSize(1);
    }

    @Test
    void aDangerWhoseSettingCannotBeReadCostsOnlyItself() {
        start();
        shared.put(TOXIN.id(), TOXIN);
        settings.speed(Danger.RADIATION, 1);
        settings.broken.add(TOXIN.id());
        answers.add(1.0);

        seconds(600);

        assertThat(body.afflictions).containsExactly(Affliction.NOT_HEALING);
        assertThat(log.lines).filteredOn(line -> line.contains(TOXIN.id())).hasSize(1);
    }

    @Test
    void aSettingThatCannotBeReadIsNoErrorWhenEverythingElseIsOff() {
        start();
        shared.put(TOXIN.id(), TOXIN);
        settings.broken.add(TOXIN.id());

        seconds(5);

        assertThat(body.harm).isEmpty();
    }

    @Test
    void oneOfOursWithASettingThatCannotBeReadCostsOnlyItself() {
        registry.register("mymod", 0, TOXIN);
        settings.speed(TOXIN, 1);
        answers.add(1.0);
        start();
        settings.broken.add(Danger.RADIATION.id());

        seconds(30);

        assertThat(body.harm).containsKey(TOXIN);
    }

    static EntryTable<Danger> table(Map<String, Danger> shared) {
        return table(shared, Danger::id);
    }

    static <T> EntryTable<T> table(Map<String, T> shared, java.util.function.Function<T, String> id) {
        return new EntryTable<>() {
            @Override
            public Subscription put(String modId, int priority, T entry) {
                shared.put(id.apply(entry), entry);
                return () -> shared.remove(id.apply(entry), entry);
            }

            @Override
            public Collection<T> all() {
                return List.copyOf(shared.values());
            }
        };
    }

    private static Danger danger(String id) {
        return new Danger(
                id,
                "Toxin",
                10,
                0,
                0.1,
                Optional.of(Affliction.SLOWED),
                Optional.empty(),
                false,
                true,
                new Danger.Texts("first", Optional.empty(), "harm", Optional.of("died")));
    }

    private void seconds(int count) {
        for (int i = 0; i < count; i++) {
            turn.accept(body);
        }
    }

    private void start() {
        EntryTable<Danger> table = table(shared);
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(PlaceSettings.class, settings);
        offered.put(DangerTables.class, (DangerTables) () -> table);
        offered.put(DangerSources.class, (DangerSources) (danger, player, spot) ->
                shared.containsKey(danger) && (danger.equals(TOXIN.id()) || danger.equals(Danger.RADIATION.id()))
                        ? List.copyOf(answers)
                        : List.of());
        offered.put(DangerWarnings.class, (DangerWarnings)
                (player, danger, stage) -> warnings.add(danger.id() + " " + stage));
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, log);
        module.setup(context);
        module.start(context);
    }

    @Test
    void aFaultIsLoggedAgainAtOnceOnlyWhenItsKindChanges() {
        RuntimeException[] broken = {new IllegalStateException("no settings")};
        net.ofatech.multiversaltale.domain.ports.config.PlaceSettings faulty =
                (net.ofatech.multiversaltale.domain.ports.config.PlaceSettings)
                        java.lang.reflect.Proxy.newProxyInstance(
                                getClass().getClassLoader(),
                                new Class<?>[] {net.ofatech.multiversaltale.domain.ports.config.PlaceSettings.class},
                                (proxy, method, args) -> {
                                    if (broken[0] != null) {
                                        throw broken[0];
                                    }
                                    return 1.0;
                                });

        registry.speed(faulty, TOXIN);
        registry.speed(faulty, TOXIN);
        assertThat(log.lines).hasSize(1);

        broken[0] = new UnsupportedOperationException("another thing");
        registry.speed(faulty, TOXIN);
        assertThat(log.lines).hasSize(2);

        broken[0] = null;
        assertThat(registry.speed(faulty, TOXIN)).isOne();
        // Back after a good turn: still within the minute.
        broken[0] = new UnsupportedOperationException("another thing");
        registry.speed(faulty, TOXIN);
        assertThat(log.lines).hasSize(2);
    }

    @Test
    void aBadAnswerAfterAGoodOneWaitsForTheMinute() {
        registry.register("mymod", 0, TOXIN);
        settings.speed(TOXIN, 1);
        answers.add(Double.NaN);
        start();
        seconds(2);
        answers.set(0, 0.5);
        seconds(1);
        answers.set(0, Double.NaN);
        seconds(2);

        assertThat(log.lines).filteredOn(line -> line.startsWith("WARN")).hasSize(1);
    }

    @Test
    void anErrorFromAskingTheSourcesCountsAsNothing() {
        registry.sources((danger, player, spot) -> {
            throw new StackOverflowError();
        });

        assertThat(registry.added(TOXIN, body.player(), HOME)).isZero();
        assertThat(registry.added(TOXIN, body.player(), HOME)).isZero();
        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);
    }

    @Test
    void leavingAndComingBackDoesNotWriteTheSameFailureAgain() {
        registry.register("mymod", 0, TOXIN);
        settings.speed(TOXIN, 1);
        answers.add(Double.NaN);
        start();
        seconds(2);

        events.publish(new net.ofatech.multiversaltale.domain.event.PlayerLeft(
                new net.ofatech.multiversaltale.domain.model.PlayerInfo(body.player(), "Ana")));
        events.publish(new net.ofatech.multiversaltale.domain.event.PlayerJoined(
                new net.ofatech.multiversaltale.domain.model.PlayerInfo(body.player(), "Ana")));
        seconds(2);

        assertThat(log.lines).filteredOn(line -> line.startsWith("WARN")).hasSize(1);
    }
}
