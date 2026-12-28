package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.DangerNow;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerKeep;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DangerModuleTest {

    private static final Spot IN_SPACE = new Spot("test_space", 0, 0, 0);
    private static final Spot AT_HOME = new Spot("default", 0, 0, 0);

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final List<String> warnings = new ArrayList<>();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeBody body = new FakeBody(IN_SPACE);
    private Consumer<LivingBody> turn;
    private long nanos;
    private boolean warningsFail;
    private final List<PlaceSheet> sheets = new ArrayList<>(List.of(space()));
    private final Places places = Places.withoutOwners(() -> new PlaceCatalog(sheets, List.of()));
    private final DangerModule module = new DangerModule(
            new PlaceExposure(places, SettledAir.of(places)),
            everySecond -> turn = everySecond,
            new Dangers(new RecordingLog()),
            NoZones.make(),
            events,
            () -> nanos);

    @Test
    void everyDangerShipsOff() {
        start(settings);

        seconds(100);

        assertThat(body.harm).isEmpty();
        assertThat(body.afflictions).isEmpty();
        assertThat(warnings).isEmpty();
        assertThat(body.looksAtTheSun).isZero();
    }

    @ParameterizedTest
    @CsvSource({"cold, COLD", "heat, HEAT", "radiation, RADIATION"})
    void aHigherSpeedMakesADangerHarmSooner(String path, String name) {
        Danger danger = Danger.OURS.stream()
                .filter(our -> our.path().equals(path))
                .findFirst()
                .orElseThrow();
        sheets.set(0, space(false, path.equals("heat") ? 18_000 : 1361));
        places.reload();
        body.inSun = path.equals("heat");

        int normal = secondsUntilHarm(danger, 1, name);
        int fast = secondsUntilHarm(danger, 4, name);

        assertThat(fast).isLessThanOrEqualTo(normal / 2);
    }

    private int secondsUntilHarm(Danger danger, double speed, String name) {
        Dangers dangers = new Dangers(new RecordingLog());
        DangerModule fresh = new DangerModule(
                new PlaceExposure(places, SettledAir.of(places)),
                everySecond -> turn = everySecond,
                dangers,
                NoZones.make(),
                events,
                () -> nanos);
        warnings.clear();
        settings.speed(danger, speed);
        start(fresh, settings);
        if (danger.equals(Danger.RADIATION)) {
            // Its speed is for other mods' zones only; a place's radiation is a dose.
            dangers.sources((id, player, spot) -> id.equals(danger.id()) ? List.of(1.0) : List.of());
        }
        int count = 0;
        while (!warnings.contains(name + " HARM") && count < 2000) {
            seconds(1);
            count++;
        }
        assertThat(warnings).contains(name + " HARM");
        return count;
    }

    @Test
    void aRestartKeepsTheMeters() {
        settings.speed(Danger.PRESSURE, 1);
        FakePlayerKeep store = new FakePlayerKeep();
        keep = store;
        start(settings);
        seconds(20);
        assertThat(store.writes).as("a turn never writes").isZero();
        assertThat(store.flushes).as("a turn never flushes").isZero();
        module.saveKept();

        DangerModule again = new DangerModule(
                new PlaceExposure(places, SettledAir.of(places)),
                everySecond -> turn = everySecond,
                new Dangers(new RecordingLog()),
                NoZones.make(),
                events,
                () -> nanos);
        start(again, settings);
        body.harm.clear();
        seconds(1);

        assertThat(body.harm).containsKey(Danger.PRESSURE);
        assertThat(body.afflictions).containsExactly(Affliction.PASSED_OUT);
    }

    @Test
    void dyingErasesWhatWasKept() {
        settings.speed(Danger.PRESSURE, 1);
        FakePlayerKeep store = new FakePlayerKeep();
        keep = store;
        start(settings);
        seconds(5);
        module.saveKept();
        assertThat(store.kept).isNotEmpty();

        body.dead = true;
        seconds(1);
        module.saveKept();

        assertThat(store.kept).isEmpty();
    }

    @Test
    void theLevelOfADangerNoModBringsNowIsNotErased() {
        settings.speed(Danger.PRESSURE, 1);
        FakePlayerKeep store = new FakePlayerKeep();
        store.kept.put(body.player().value() + "meters", Map.of("other:mod", 0.4));
        keep = store;
        start(settings);
        seconds(5);
        module.saveKept();

        assertThat(store.kept.get(body.player().value() + "meters"))
                .containsEntry("other:mod", 0.4)
                .containsKey(Danger.PRESSURE.id());

        body.dead = true;
        seconds(1);
        module.saveKept();

        assertThat(store.kept).isEmpty();
    }

    @Test
    void withoutControlCoresSettingsNothingHappens() {
        start(null);

        seconds(100);

        assertThat(body.harm).isEmpty();
    }

    @Test
    void noPressureMakesAPlayerPassOutAndThenHurts() {
        settings.speed(Danger.PRESSURE, 1);
        start(settings);

        seconds(9);
        assertThat(body.afflictions).isEmpty();
        assertThat(body.harm).isEmpty();

        seconds(11);
        assertThat(body.afflictions).containsExactly(Affliction.PASSED_OUT);
        assertThat(body.harm.get(Danger.PRESSURE)).isCloseTo(0.5, within(1e-6));
        assertThat(warnings).containsExactly("PRESSURE FIRST_SIGN", "PRESSURE HARM");
    }

    @Test
    void aFrozenPlayerIsSlowAndTheSunWarmsThemFirst() {
        // On ground with a hot day, not in open space, where the sun warms nobody this far out.
        sheets.set(0, space(false, 1361));
        places.reload();
        settings.speed(Danger.COLD, 1);
        settings.speed(Danger.HEAT, 1);
        start(settings);

        seconds(60);
        assertThat(body.afflictions).containsExactly(Affliction.SLOWED);
        assertThat(warnings).containsExactly("COLD FIRST_SIGN", "COLD SOON", "COLD HARM");

        body.inSun = true;
        seconds(10);
        assertThat(body.afflictions).isEmpty();
        assertThat(body.harm).doesNotContainKey(Danger.HEAT);
        assertThat(warnings).endsWith("COLD FIRST_SIGN").noneMatch(warning -> warning.startsWith("HEAT"));
    }

    /** The place's dose is ScienceCore's; counted here too it would be taken twice. */
    @Test
    void aPlacesRadiationGoesToScienceCoreAndNotToOurMeter() {
        settings.speed(Danger.RADIATION, 10);
        start(settings);

        seconds(700);

        assertThat(dose.millisievertPerDay(body.player())).contains(1000.0);
        assertThat(module.now(body.player())).doesNotContainKey(Danger.RADIATION.id());
        assertThat(body.afflictions).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"0, 1000", "1, 500", "2, 250", "4, 62.5", "9, 62.5"})
    void eachFullBlockAboveHalvesThePlacesRadiation(int blocks, double left) {
        settings.speed(Danger.RADIATION, 1);
        body.fullAbove = blocks;
        start(settings);

        seconds(1);

        assertThat(dose.millisievertPerDay(body.player())).contains(left);
    }

    @ParameterizedTest
    @CsvSource({"off", "unknown", "death", "left", "elsewhere"})
    void thereIsNoRateToTellWhen(String why) {
        settings.speed(Danger.RADIATION, 1);
        start(settings);
        seconds(1);
        assertThat(dose.millisievertPerDay(body.player())).isPresent();

        switch (why) {
            case "off" -> settings.speed(Danger.RADIATION, 0);
            case "unknown" -> {
                sheets.set(0, space(true, 1361));
                places.reload();
            }
            case "death" -> body.dead = true;
            case "left" -> left();
            default -> body.head = AT_HOME;
        }
        seconds(1);

        assertThat(dose.millisievertPerDay(body.player())).isEmpty();
    }

    @Test
    void theStrongerAreStillToldOfAPlacesRadiationAsStronglyAsBefore() {
        settings.speed(Danger.RADIATION, 1);
        rating = Rating.STRONGER;
        body.fullAbove = 4;
        start(settings);

        seconds(1);
        body.suit = Optional.of(Suit.basic(Suit.BASIC_GAS));
        seconds(1);

        assertThat(exposed).containsExactly(1.0, 0.5);
    }

    @Test
    void theSuitAnswersForTheDoseAlsoWithOurDangerOff() {
        start(settings);
        seconds(1);
        assertThat(dose.suitCover(body.player())).isZero();

        body.suit = Optional.of(Suit.basic(0));
        seconds(1);
        assertThat(dose.suitCover(body.player())).isEqualTo(0.5);

        left();
        assertThat(dose.suitCover(body.player())).isZero();
    }

    @ParameterizedTest
    @CsvSource({"true", "false"})
    void aClearedDoseEmptiesOurMeterToo(boolean leavesFirst) {
        settings.speed(Danger.RADIATION, 1);
        FakePlayerKeep store = new FakePlayerKeep();
        store.kept.put(body.player().value() + "meters", Map.of(Danger.RADIATION.id(), 1.0));
        keep = store;
        start(settings);
        seconds(1);
        assertThat(module.now(body.player())).containsKey(Danger.RADIATION.id());

        dose.cleared(body.player());
        if (leavesFirst) {
            left();
        } else {
            seconds(1);
            assertThat(module.now(body.player())).doesNotContainKey(Danger.RADIATION.id());
        }
        module.saveKept();

        assertThat(store.kept.getOrDefault(body.player().value() + "meters", Map.of()))
                .doesNotContainKey(Danger.RADIATION.id());
    }

    @Test
    void theAirSpeedChangesHytalesBreathAndLeavesItAloneAtOne() {
        settings.speed(Danger.AIR, 1);
        start(settings);
        seconds(1);
        assertThat(body.breath).isZero();
        assertThat(warnings).containsExactly("AIR FIRST_SIGN");

        settings.speed(Danger.AIR, 2);
        seconds(1);
        assertThat(body.breath).isCloseTo(-0.06, within(1e-9));

        settings.speed(Danger.AIR, 0.5);
        seconds(1);
        assertThat(body.breath).isCloseTo(-0.03, within(1e-9));
    }

    @Test
    void whoeverNeedsNoAirGetsHytalesBreathBack() {
        settings.speed(Danger.AIR, 1);
        rating = net.ofatech.multiversaltale.domain.model.danger.Rating.IMMUNE;
        start(settings);

        seconds(1);

        assertThat(body.breath).isCloseTo(0.06, within(1e-9));
        assertThat(warnings).isEmpty();
    }

    @Test
    void leavingThePlaceEmptiesTheMetersAndClearsTheWarnings() {
        allOn();
        start(settings);
        seconds(20);

        body.head = AT_HOME;
        seconds(60);

        assertThat(body.afflictions).isEmpty();
        assertThat(warnings).contains("PRESSURE NONE", "COLD NONE", "AIR NONE");
        int before = body.looksAtTheSun;
        seconds(1);
        assertThat(body.looksAtTheSun).isEqualTo(before);
    }

    @Test
    void aPlayerWhoCannotBeHurtIsNotExposed() {
        allOn();
        start(settings);
        body.canBeHurt = false;

        seconds(60);

        assertThat(body.harm).isEmpty();
        assertThat(body.breath).isZero();
        assertThat(body.afflictions).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @Test
    void deathClearsEverything() {
        allOn();
        start(settings);
        seconds(20);
        double harmed = body.harm.get(Danger.PRESSURE);

        body.dead = true;
        seconds(1);
        assertThat(body.afflictions).isEmpty();
        assertThat(body.harm.get(Danger.PRESSURE)).isEqualTo(harmed);

        body.dead = false;
        seconds(9);
        assertThat(body.harm.get(Danger.PRESSURE)).isEqualTo(harmed);
    }

    @Test
    void leavingTheServerNeitherHealsNorHarmsAndTheWarningIsShownAgain() {
        List<String> fainted = new java.util.ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.PassedOut.class, e -> fainted.add("out"));
        settings.speed(Danger.PRESSURE, 1);
        start(settings);
        seconds(5);
        warnings.clear();

        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
        events.publish(new PlayerJoined(new PlayerInfo(body.player(), "Ana")));
        seconds(1);
        assertThat(warnings).containsExactly("PRESSURE FIRST_SIGN");

        seconds(4);
        assertThat(body.afflictions).containsExactly(Affliction.PASSED_OUT);
        seconds(2);
        assertThat(fainted).containsExactly("out");
    }

    @Test
    void passingOutReachesOtherModsOnTheNewsThread() throws Exception {
        java.util.concurrent.CompletableFuture<Thread> told = new java.util.concurrent.CompletableFuture<>();
        events.subscribe(
                net.ofatech.multiversaltale.domain.event.PassedOut.class, e -> told.complete(Thread.currentThread()));
        events.handOffWhen(() -> false);
        settings.speed(Danger.PRESSURE, 1);
        start(settings);
        seconds(12);

        assertThat(told).succeedsWithin(java.time.Duration.ofSeconds(5)).isNotSameAs(Thread.currentThread());
        events.clear();
    }

    @Test
    void shuttingDownStopsTheDangers() {
        allOn();
        start(settings);

        module.shutdown();
        seconds(60);

        assertThat(body.harm).isEmpty();
    }

    private net.ofatech.multiversaltale.domain.model.danger.Rating rating =
            net.ofatech.multiversaltale.domain.model.danger.Rating.NORMAL;

    private final List<Double> exposed = new ArrayList<>();
    private net.ofatech.multiversaltale.domain.ports.game.RadiationOffers.Source dose;

    private void allOn() {
        for (Danger danger : Danger.OURS) {
            settings.speed(danger, 1);
        }
    }

    private void seconds(int count) {
        for (int i = 0; i < count; i++) {
            turn.accept(body);
        }
    }

    private FakePlayerKeep keep;

    private void start(FakePlaceSettings found) {
        start(module, found);
    }

    private void start(DangerModule module, FakePlaceSettings found) {
        Map<Class<?>, Object> kept = new HashMap<>();
        if (keep != null) {
            kept.put(net.ofatech.multiversaltale.domain.ports.place.PlayerKeep.class, keep);
        }
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(DangerWarnings.class, (DangerWarnings) (player, danger, stage) -> {
            if (warningsFail) {
                throw new NoClassDefFoundError("old/Api");
            }
            warnings.add(danger.path().toUpperCase(Locale.ROOT) + " " + stage);
        });
        if (found != null) {
            offered.put(PlaceSettings.class, found);
        }
        offered.put(
                net.ofatech.multiversaltale.domain.ports.game.DangerRatings.class,
                new net.ofatech.multiversaltale.domain.ports.game.DangerRatings() {
                    @Override
                    public Rating rating(PlayerId player, String danger) {
                        return rating;
                    }

                    @Override
                    public void exposed(PlayerId player, String danger, double strength) {
                        exposed.add(strength);
                    }
                });
        offered.put(
                net.ofatech.multiversaltale.domain.ports.game.RadiationOffers.class,
                (net.ofatech.multiversaltale.domain.ports.game.RadiationOffers) source -> {
                    dose = source;
                    return () -> {};
                });
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.getOrDefault(capability, kept.get(capability)))
                        .map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, new RecordingLog());
        module.setup(context);
        module.start(context);
    }

    @Test
    void otherModsCanReadAPlayersDangersAndHearThemStartAndEnd() {
        List<String> said = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerStarted.class, e -> said.add("+" + e.danger()));
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerEnded.class, e -> said.add("-" + e.danger()));
        settings.speed(Danger.PRESSURE, 2);
        start(settings);

        seconds(1);

        WorldsService api = new WorldsService(
                places, world -> true, new FakeWorldClocks(), new FakeSkyWorlds(), module, new RecordingLog());

        DangerNow pressure = api.dangers(body.player()).get(Danger.PRESSURE.id());
        assertThat(pressure.speed()).isEqualTo(2);
        assertThat(pressure.level()).isGreaterThan(0);
        assertThat(api.dangers(body.player())).containsOnlyKeys(Danger.PRESSURE.id());
        assertThat(said).containsExactly("+" + Danger.PRESSURE.id());

        body.head = AT_HOME;
        seconds(100);

        assertThat(api.dangers(body.player())).isEmpty();
        assertThat(said).containsExactly("+" + Danger.PRESSURE.id(), "-" + Danger.PRESSURE.id());
    }

    @Test
    void aDeadPlayerHasNoDangersToRead() {
        settings.speed(Danger.PRESSURE, 1);
        start(settings);
        seconds(1);

        body.dead = true;
        seconds(1);

        assertThat(module.now(body.player())).isEmpty();
    }

    @Test
    void aPlayerWhoLeftHasNoDangersToRead() {
        settings.speed(Danger.PRESSURE, 1);
        start(settings);
        seconds(1);

        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "name")));

        assertThat(module.now(body.player())).isEmpty();
    }

    private List<String> heard() {
        List<String> said = new ArrayList<>();
        events.subscribe(
                net.ofatech.multiversaltale.domain.event.DangerStarted.class,
                e -> said.add("+" + module.now(e.player()).containsKey(e.danger())));
        events.subscribe(
                net.ofatech.multiversaltale.domain.event.DangerEnded.class,
                e -> said.add("-"
                        + Optional.ofNullable(module.now(e.player()).get(e.danger()))
                                .map(now -> now.stage().name())
                                .orElse("gone")));
        settings.speed(Danger.PRESSURE, 1);
        start(settings);
        return said;
    }

    @Test
    void aListenerAsksAndGetsTheNewAnswer() {
        List<String> said = heard();
        seconds(1);
        body.dead = true;
        seconds(1);

        assertThat(said).containsExactly("+true", "-gone");
    }

    @Test
    void aPlayerWhoLeavesInDangerHearsItEndAndALateTurnDoesNotBringThemBack() {
        List<String> said = heard();
        seconds(1);

        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "name")));
        seconds(30);

        assertThat(body.harm).isEmpty();
        assertThat(said).containsExactly("+true", "-gone");
        assertThat(module.now(body.player())).isEmpty();

        events.publish(new PlayerJoined(new PlayerInfo(body.player(), "name")));
        seconds(1);

        assertThat(said).containsExactly("+true", "-gone", "+true");
    }

    @Test
    void anEventStillGoesOutWhenTheWarningCannotBeShown() {
        warningsFail = true;
        List<String> said = heard();

        seconds(1);

        assertThat(said).containsExactly("+true");
    }

    /** Open space beside a made-up hot star, with the player in its light. */
    private void besideAHotStar() {
        sheets.set(0, space(true, 18_000));
        places.reload();
        settings.speed(Danger.HEAT, 1);
        body.inSun = true;
    }

    @ParameterizedTest
    @CsvSource({"NORMAL, 60", "RESISTANT, 120", "WEAK, 30"})
    void theBurnShowsFromTheMomentTheStarsHeatHarms(Rating answer, int untilFull) {
        besideAHotStar();
        rating = answer;
        start(settings);

        seconds(untilFull - 1);
        assertThat(body.afflictions).doesNotContain(Affliction.BURNING);
        seconds(2);
        assertThat(body.afflictions).contains(Affliction.BURNING);
        assertThat(body.harm).containsKey(Danger.HEAT);
    }

    @ParameterizedTest
    @CsvSource({"IMMUNE", "STRONGER"})
    void whomTheHeatDoesNotHarmDoesNotBurn(Rating answer) {
        besideAHotStar();
        rating = answer;
        start(settings);

        seconds(200);

        assertThat(body.afflictions).isEmpty();
        assertThat(body.harm).isEmpty();
    }

    @Test
    void theSuitKeepsTheStarsHeatAway() {
        besideAHotStar();
        body.suit = Optional.of(Suit.basic(Suit.BASIC_GAS));
        start(settings);

        seconds(200);

        assertThat(body.afflictions).doesNotContain(Affliction.BURNING);
        assertThat(body.harm).doesNotContainKey(Danger.HEAT);
    }

    @ParameterizedTest
    @CsvSource({"shade", "death", "another world"})
    void theBurnGoesWhenTheHarmStops(String how) {
        besideAHotStar();
        start(settings);
        seconds(61);
        assertThat(body.afflictions).contains(Affliction.BURNING);

        switch (how) {
            case "shade" -> body.inSun = false;
            case "death" -> body.dead = true;
            default -> body.head = AT_HOME;
        }
        seconds(1);

        assertThat(body.afflictions).doesNotContain(Affliction.BURNING);
    }

    /** A hot surface keeps today's rules, also for someone who comes there burning. */
    @Test
    void theHeatOfASurfaceShowsNoBurn() {
        sheets.set(0, space(false, 18_000));
        places.reload();
        settings.speed(Danger.HEAT, 1);
        body.inSun = true;
        start(settings);

        seconds(200);

        assertThat(body.harm).containsKey(Danger.HEAT);
        assertThat(body.afflictions).doesNotContain(Affliction.BURNING);
    }

    static PlaceSheet space(boolean floating, double sunlight) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "test:space",
                "name",
                "none",
                "weather",
                unknown,
                known(0),
                new Fact.Unknown<>("?"),
                known(116),
                known(400),
                known(sunlight),
                unknown,
                unknown,
                floating,
                List.of());
    }

    static PlaceSheet space() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "test:space",
                "name",
                "none",
                "weather",
                unknown,
                known(0),
                new Fact.Unknown<>("?"),
                known(116),
                unknown,
                known(1361),
                unknown,
                known(1000),
                true,
                List.of());
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    private List<String> said() {
        List<String> said = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerStarted.class, e -> said.add("+"));
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerEnded.class, e -> said.add("-"));
        settings.speed(Danger.PRESSURE, 1);
        start(settings);
        return said;
    }

    private void elsewhere(Runnable work) {
        Thread thread = new Thread(work);
        thread.start();
        try {
            thread.join(2000);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        assertThat(thread.isAlive()).as("nobody waits for a lock").isFalse();
    }

    private void left() {
        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "name")));
    }

    private void joined() {
        events.publish(new PlayerJoined(new PlayerInfo(body.player(), "name")));
    }

    @Test
    void aLeaveWhileATurnIsTellingSendsTheEndAfterTheStart() {
        List<String> said = said();
        settings.speed(Danger.AIR, 2);
        List<String> meanwhile = new ArrayList<>();
        boolean[] first = {true};
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerStarted.class, e -> {
            if (!first[0]) {
                return;
            }
            first[0] = false;
            elsewhere(this::left);
            meanwhile.addAll(said);
        });

        seconds(1);

        assertThat(meanwhile).containsExactly("+");
        assertThat(said).containsExactly("+", "+", "-", "-");
        assertThat(body.breath).isZero();
        assertThat(module.now(body.player())).isEmpty();
    }

    @Test
    void aRejoinWhileThatTurnStillRunsDoesNotLoseTheEnd() {
        List<String> said = said();
        boolean[] once = {true};
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerStarted.class, e -> {
            if (once[0]) {
                once[0] = false;
                elsewhere(() -> {
                    left();
                    joined();
                });
            }
        });

        seconds(1);
        assertThat(said).containsExactly("+", "-");

        seconds(1);
        assertThat(said).containsExactly("+", "-", "+");
    }

    @Test
    void aTurnThatFindsThePlayerGoneTellsNothingAndHarmsNobody() {
        List<String> said = said();
        settings.speed(Danger.AIR, 2);
        body.onHead = () -> elsewhere(this::left);

        seconds(1);

        assertThat(said).isEmpty();
        assertThat(body.harm).isEmpty();
        assertThat(body.breath).isZero();
        assertThat(module.now(body.player())).isEmpty();
    }

    @Test
    void aTurnWhileTheLeaveIsStillTellingWaitsForTheNextSecond() {
        List<String> said = said();
        List<String> meanwhile = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerEnded.class, e -> {
            joined();
            elsewhere(() -> seconds(1));
            meanwhile.addAll(said);
        });
        seconds(1);

        left();

        assertThat(meanwhile).containsExactly("+", "-");
        seconds(1);
        assertThat(said).containsExactly("+", "-", "+");
    }

    @Test
    void aPlayerWhoLeftLongAgoIsForgotten() {
        start(settings);
        seconds(1);
        left();

        nanos += java.time.Duration.ofMinutes(2).toNanos();
        events.publish(new PlayerLeft(new PlayerInfo(
                new net.ofatech.multiversaltale.domain.model.PlayerId(java.util.UUID.randomUUID()), "b")));

        assertThat(module.watched()).isOne();
    }

    @Test
    void everyStartHasItsEndWhenTurnsAndLeavesRunAtOnce() throws Exception {
        settings.speed(Danger.AIR, 2);
        start(settings);
        List<String> said = java.util.Collections.synchronizedList(new ArrayList<>());
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerStarted.class, e -> said.add("+"));
        events.subscribe(net.ofatech.multiversaltale.domain.event.DangerEnded.class, e -> said.add("-"));
        PlayerInfo ana = new PlayerInfo(body.player(), "Ana");
        java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
        Thread turns = new Thread(() -> {
            while (!done.get()) {
                turn.accept(body);
            }
        });

        turns.start();
        // Without this the rounds can all be over before the other thread has had a turn.
        long giveUp = System.nanoTime() + 5_000_000_000L;
        while (said.isEmpty() && System.nanoTime() < giveUp) {
            Thread.onSpinWait();
        }
        for (int round = 0; round < 20_000; round++) {
            events.publish(new PlayerLeft(ana));
            events.publish(new PlayerJoined(ana));
            if (round % 7 == 0) {
                Thread.yield();
            }
        }
        done.set(true);
        turns.join();
        events.publish(new PlayerLeft(ana));

        assertThat(said).isNotEmpty();
        for (int i = 0; i < said.size(); i++) {
            assertThat(said.get(i)).as("event " + i).isEqualTo(i % 2 == 0 ? "+" : "-");
        }
        assertThat(said.size()).isEven();
    }

    @Test
    void noPressureKillsInThirtySeconds() {
        settings.speed(Danger.PRESSURE, 1);
        start(settings);

        seconds(29);
        assertThat(body.harm.get(Danger.PRESSURE)).isLessThan(1);
        seconds(1);

        assertThat(body.harm.get(Danger.PRESSURE)).isCloseTo(1, within(1e-6));
    }
}
