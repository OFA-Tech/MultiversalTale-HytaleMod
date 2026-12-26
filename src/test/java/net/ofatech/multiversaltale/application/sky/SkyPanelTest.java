package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.EclipseKind;
import net.ofatech.multiversaltale.domain.model.sky.EclipseLimits;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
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
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SkyPanelTest {

    private static final String MAIN = "default";

    private final PlayerId admin = new PlayerId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private final PlayerId guest = new PlayerId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
    private final RecordingLog log = new RecordingLog();
    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final DomainEventBus events = new DomainEventBus(log);
    private final SkyEntries entries = new SkyEntries(new FakeSkyFiles(), log, new FakeClock());
    private final Translations english = (player, key) -> Lang.read("en-US").getOrDefault(key, key);
    private String world = MAIN;
    private SkyRunner runner;
    private SkyPanel panel;
    private Places places;

    @TempDir
    Path folder;

    @BeforeEach
    void setUp() {
        SkyModule module = new SkyModule(entries);
        ModuleContext context = context(Optional.of(new FakeSkyTables()));
        module.setup(context);
        module.start(context);
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:hand", "Falling stars", SkyMoment.NEVER)
                                .minutes(600)
                                .build());
        // The shipped sheets: without the Sun and the Moon there are no eclipses.
        places = Places.withoutOwners(() -> new PlaceFiles(PlaceFiles.shipped(), folder, log).load());
        runner = new SkyRunner(
                entries,
                places,
                name -> true,
                clocks,
                new FakeSkyWorlds(MAIN),
                new FakeMessenger(),
                english,
                (player, permission) -> player.equals(admin),
                events,
                new net.ofatech.multiversaltale.fakes.FakeCrops());
        runner.start(context);
        panel = new SkyPanel(
                runner,
                new NoMovers() {
                    @Override
                    public Optional<Spot> feet(PlayerId player) {
                        return Optional.of(new Spot(world, 0, 0, 0));
                    }
                },
                english,
                (player, permission) -> player.equals(admin) && permission.equals(SkyRunner.RUN));
        clocks.times.put(MAIN, SkyModel.time(2.5));
        clocks.main = SkyModel.time(2.5);
    }

    private void at(double day) {
        clocks.main = SkyModel.time(day);
        scheduler.runAll();
    }

    @Test
    void thePartSaysWhatRunsAndWhatComes() {
        SkyPanel.Part part = panel.part(admin);

        assertThat(part.lines().getFirst()).startsWith("Season: Spring, day 3, ");
        assertThat(part.lines().get(1)).startsWith("Moon: ");
        assertThat(part.lines().get(2)).isEqualTo("Sky: nothing special now");
        assertThat(part.lines()).anyMatch(line -> line.startsWith("Solar eclipse: days away: "));
        assertThat(part.lines()).anyMatch(line -> line.startsWith("Lunar eclipse: days away: "));
        assertThat(part.lines()).anyMatch(line -> line.startsWith("Falling stars: only by hand"));
        assertThat(part.lines()).anyMatch(line -> line.startsWith("Longest wait for a solar eclipse, in days: "));
        assertThat(part.lines()).anyMatch(line -> line.startsWith("Longest wait for a lunar eclipse, in days: "));
    }

    @Test
    void itSaysBeforehandThatTheSunOrMoonIsNotUp() {
        // Midnight: no sun. Noon: no moon.
        at(3.0);
        assertThat(line("Solar eclipse")).endsWith("(no sunlight now)");
        assertThat(line("Lunar eclipse")).doesNotContain("not up");

        at(3.5);
        assertThat(line("Solar eclipse")).doesNotContain("not up");
        assertThat(line("Lunar eclipse")).endsWith("(the moon is not up now)");
    }

    @Test
    void onlyAdminsGetButtonsAndStopWorksOnlyWhileSomethingRuns() {
        assertThat(panel.part(guest).buttons()).isEmpty();
        assertThat(panel.part(admin).buttons())
                .extracting(button -> button.action() + " " + button.enabled())
                .contains(
                        "sky:start:test:hand true", "sky:start:multiversaltale:solar_eclipse true", "sky:stop: false");

        panel.start(admin, "test:hand");
        at(2.51);

        assertThat(panel.part(admin).lines()).contains("Sky now: Falling stars");
        assertThat(panel.part(admin).buttons())
                .extracting(button -> button.action() + " " + button.enabled())
                .anyMatch(button -> button.startsWith("sky:stop:test:hand@") && button.endsWith(" true"));
    }

    @Test
    void anEventIsStartedByItsIdItsShortNameOrItsTitle() {
        assertThat(panel.start(admin, "test:hand")).isEqualTo("Falling stars started.");
        assertThat(panel.start(admin, "--event=test:hand")).isEqualTo("Falling stars started.");
        assertThat(panel.start(admin, "hand")).isEqualTo("Falling stars started.");
        assertThat(panel.start(admin, "solar_eclipse")).isEqualTo("Solar eclipse started.");
        assertThat(panel.start(admin, "falling stars")).isEqualTo("Falling stars started.");
        assertThat(panel.stop(admin)).isEqualTo("Sky event stopped.");
    }

    @Test
    void theAnswerSaysWhyNothingHappened() {
        assertThat(panel.start(guest, "test:hand")).isEqualTo("You may not run sky events.");
        assertThat(panel.stop(guest)).isEqualTo("You may not run sky events.");
        assertThat(panel.start(admin, "none")).isEqualTo("This world has no sky event of that name.");
        assertThat(panel.stop(admin)).isEqualTo("No sky event is running here.");

        world = "somewhere_else";
        assertThat(panel.start(admin, "test:hand")).isEqualTo("This world has no sky events now.");
        assertThat(panel.text(admin)).isEqualTo("This world has no sky events now.");
        assertThat(panel.part(admin).lines()).isEmpty();
        assertThat(panel.part(admin).buttons()).isEmpty();
    }

    @Test
    void anotherPlaceIsToldOnlyItsOwnEvents() {
        world = places.get("multiversaltale:moon").orElseThrow().worldName();

        assertThat(panel.part(admin).lines())
                .anyMatch(line -> line.startsWith("The Earth covers the Sun"))
                .noneMatch(line -> line.startsWith("Falling stars"));
    }

    @Test
    void withEventsOffOnlyTheSeasonIsSaidAndWithBothOffNothing() {
        settings.skyEvents = false;

        assertThat(panel.part(admin).lines()).hasSize(2).first().asString().startsWith("Season: Spring");
        assertThat(panel.part(admin).buttons()).isEmpty();

        settings.seasons = false;
        // The moon is in the sky all the same.
        assertThat(panel.part(admin).lines()).singleElement().asString().startsWith("Moon: ");
        assertThat(panel.part(admin).buttons()).isEmpty();
    }

    @Test
    void theMoonsPhaseIsToldAsItIsDrawnAndOtherPlacesSayTheyHaveNone() {
        at(6.0);
        assertThat(line("Moon: ")).isEqualTo("Moon: full moon, 100% lit, up now");
        at(6.5);
        assertThat(line("Moon: ")).endsWith("not up now");

        world = places.get("multiversaltale:moon").orElseThrow().worldName();
        assertThat(panel.part(admin).lines())
                .contains("This world has no moon.")
                .noneMatch(l -> l.startsWith("Moon: "));
    }

    @Test
    void thePageSaysWhetherHowOftenEclipsesComeIsAGameRule() {
        assertThat(line("Eclipses: "))
                .isEqualTo("Eclipses: a game rule, of each run only the most central is seen (month of 5 days).");

        settings.moreEclipses = true;
        assertThat(line("Eclipses: ")).isEqualTo("Eclipses: a game rule, far more than in reality (month of 5 days).");

        settings.realism = Realism.REAL;
        assertThat(line("Eclipses: ")).isEqualTo("Eclipses: about as often as in reality (month of 29.53 days).");
    }

    @Test
    void theLongestWaitLinesCarryTheNumberOfTheYearTheAdminChose() {
        java.util.Set<String> solar = new java.util.HashSet<>();
        for (int year : new int[] {0, 8, 40, 364}) {
            settings.yearDays = year;
            SkyModel model = new SkyModel(SkySettings.rules(settings).orElseThrow(), limits());

            assertThat(waitOf("solar")).isEqualTo(waitLine("solar", model.longestWait(EclipseKind.SOLAR)));
            assertThat(waitOf("lunar")).isEqualTo(waitLine("lunar", model.longestWait(EclipseKind.LUNAR)));
            solar.add(waitOf("solar"));
        }

        assertThat(solar).hasSizeGreaterThan(1);
    }

    private String waitOf(String kind) {
        return panel.part(admin).lines().stream()
                .filter(l -> l.startsWith("Longest wait for a " + kind) || l.startsWith("No two " + kind))
                .findFirst()
                .orElseThrow();
    }

    private static String waitLine(String kind, java.util.OptionalDouble days) {
        return days.isEmpty()
                ? "No two " + kind + " eclipses in 400 years."
                : "Longest wait for a " + kind + " eclipse, in days: " + (long) Math.ceil(days.getAsDouble());
    }

    private Optional<EclipseLimits> limits() {
        return places.body("multiversaltale:sun")
                .flatMap(sun -> places.body(SkyEvent.MAIN_WORLD)
                        .flatMap(earth -> places.body("multiversaltale:moon")
                                .flatMap(moon -> EclipseLimits.of(sun, earth, moon))));
    }

    @Test
    void everyTextIsInEveryLanguage() {
        for (String language : Lang.LANGUAGES) {
            assertThat(Lang.read(language))
                    .containsKeys(SkyPanel.TEXTS.stream()
                            .map(key -> "multiversaltale." + key)
                            .toArray(String[]::new));
        }
    }

    private String line(String start) {
        return panel.part(admin).lines().stream()
                .filter(line -> line.startsWith(start))
                .findFirst()
                .orElseThrow();
    }

    private ModuleContext context(Optional<net.ofatech.multiversaltale.domain.ports.place.SkyTables> tables) {
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                if (capability == PlaceSettings.class) {
                    return Optional.of(capability.cast(settings));
                }
                return tables.filter(capability::isInstance).map(capability::cast);
            }
        };
        return new ModuleContext(capabilities, null, events, scheduler, log);
    }

    @Test
    void theSunIsSaidToBeDownExactlyWhileItGivesNoLight() {
        clocks.sunrise = 4.03;
        clocks.sunset = 17.57;

        at(3 + 18.0 / 24);
        assertThat(line("Solar eclipse")).endsWith("(no sunlight now)");

        at(4 + 4.4 / 24);
        assertThat(line("Solar eclipse")).doesNotContain("not up");
        // The moon is where it was: only the sun's light is Hytale's to say.
        assertThat(line("Lunar eclipse")).doesNotContain("not up");
    }
}
