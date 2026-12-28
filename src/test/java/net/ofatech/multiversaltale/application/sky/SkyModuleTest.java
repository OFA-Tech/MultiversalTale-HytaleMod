package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.api.SkyApi;
import net.ofatech.multiversaltale.api.SkyEventHandle;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.model.sky.Season;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.model.sky.WeatherKind;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeSkyFiles;
import net.ofatech.multiversaltale.fakes.FakeSkyTables;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.Lang;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonSkyFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SkyModuleTest {

    private static final SkyEvent STARS = new SkyEvent(
            "test:stars",
            "Falling stars",
            SkyMoment.NIGHT,
            0.1,
            Set.of(SkyEvent.MAIN_WORLD),
            30,
            Optional.empty(),
            0,
            true);
    private static final SeasonSet WET_AND_DRY = new SeasonSet(
            "test:wet_and_dry", List.of(new Season("wet", "Wet", 1, 1.2), new Season("dry", "Dry", 2, 0.8)));

    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeSkyFiles files = new FakeSkyFiles();

    @TempDir
    Path jsonFolder;

    private final Tables tables = new Tables();
    private final SkyEntries entries = new SkyEntries(files, new RecordingLog(), new FakeClock());
    private final SkyModule module = new SkyModule(entries);
    private final SkyApi sky = new SkyService(
            entries,
            new SkyRunner(
                    entries,
                    null,
                    null,
                    new FakeWorldClocks(),
                    new FakeSkyWorlds(),
                    null,
                    null,
                    null,
                    events,
                    new net.ofatech.multiversaltale.fakes.FakeCrops()));

    @Test
    void noOtherModAddsToTheSkyUnderOurId() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sky.addEvent(
                        "multiversaltale", 0, (net.ofatech.multiversaltale.domain.model.sky.SkyEvent) null))
                .hasMessage("the mod id multiversaltale is ours");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sky.addEvent("multiversaltale", 0, "{}"))
                .hasMessage("the mod id multiversaltale is ours");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sky.addWeatherKind("multiversaltale", 0, null))
                .hasMessage("the mod id multiversaltale is ours");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sky.addSeasons("multiversaltale", 0, null))
                .hasMessage("the mod id multiversaltale is ours");
    }

    @Test
    void theReloadTellsWhatIsWrongWithTheSkyFiles() {
        start();
        files.problems = List.of(new PlaceCatalog.Problem("sky_events/a.json", "not readable"));
        files.events = List.of(new EntryChange<>("b.json", "test:stars", before -> {
            throw new IllegalArgumentException("does not fit");
        }));

        assertThat(entries.reload())
                .extracting(PlaceCatalog.Problem::file)
                .containsExactly("sky_events/a.json", "b.json");
    }

    @Test
    void weBringThreeEclipsesAndTheMainWorldsAurora() {
        start();

        assertThat(entries.events().all())
                .containsExactlyInAnyOrder(
                        eclipse("solar_eclipse", SkyMoment.SOLAR_ECLIPSE, SkyEvent.MAIN_WORLD, "MT_Solar_Eclipse"),
                        eclipse("lunar_eclipse", SkyMoment.LUNAR_ECLIPSE, SkyEvent.MAIN_WORLD, "MT_Lunar_Eclipse"),
                        eclipse("moon_eclipse", SkyMoment.LUNAR_ECLIPSE, "multiversaltale:moon", "MT_Moon_Eclipse"),
                        SkyEvent.builder("multiversaltale:aurora", "multiversaltale.sky.aurora", SkyMoment.NIGHT)
                                .chance(0.05)
                                .weather("MT_Aurora")
                                .rank(5)
                                .kind("multiversaltale:aurora")
                                .build());
    }

    @Test
    void weBringFourEqualSeasonsThatStartInSpring() {
        start();

        List<Season> seasons = entries.seasons()
                .find("multiversaltale:four_seasons")
                .orElseThrow()
                .seasons();

        assertThat(entries.seasons().all()).hasSize(1);
        assertThat(seasons).extracting(Season::id).containsExactly("spring", "summer", "autumn", "winter");
        assertThat(seasons).extracting(Season::share).containsOnly(1.0);
        assertThat(seasons).extracting(Season::crops).containsExactly(1.5, 1.0, 1.0, 0.5);
        assertThat(seasons.stream().mapToDouble(Season::crops).average().orElseThrow())
                .as("a whole year grows as much as without seasons")
                .isCloseTo(1, within(1e-9));
    }

    @Test
    void everyNameHasATextInEveryLanguage() {
        start();

        List<String> names = Stream.concat(
                        entries.events().all().stream().map(SkyEvent::name),
                        entries.seasons().all().stream()
                                .flatMap(set -> set.seasons().stream())
                                .map(Season::name))
                .toList();

        assertThat(names).hasSize(8);
        for (String language : Lang.LANGUAGES) {
            assertThat(Lang.read(language)).containsKeys(names.toArray(String[]::new));
        }
    }

    @Test
    void otherModsAddEntriesBeforeAndAfterTheStart() {
        sky.addEvent("test", 0, STARS);
        start();
        sky.addSeasons("test", 0, WET_AND_DRY);

        assertThat(entries.events().find("test:stars")).contains(STARS);
        assertThat(entries.seasons().find("test:wet_and_dry")).contains(WET_AND_DRY);
    }

    @Test
    void theModAndItsPriorityArePassedOn() {
        start();

        sky.addEvent("test", 7, STARS);
        sky.addSeasons("other", -1, WET_AND_DRY);

        assertThat(tables.events.puts).contains("test test:stars 7");
        assertThat(tables.seasons.puts).contains("other test:wet_and_dry -1");
    }

    @Test
    void closingTakesTheEntryOutAgain() {
        start();
        Subscription event = sky.addEvent("test", 0, STARS);
        Subscription set = sky.addSeasons("test", 0, WET_AND_DRY);
        assertThat(entries.events().find("test:stars")).isPresent();
        assertThat(entries.seasons().find("test:wet_and_dry")).isPresent();

        event.close();
        set.close();

        assertThat(entries.events().find("test:stars")).isEmpty();
        assertThat(entries.seasons().find("test:wet_and_dry")).isEmpty();
    }

    @Test
    void anAddonAddsAWeatherKindAndClosesIt() {
        WeatherKind kind =
                WeatherKind.builder("mymod:acid", "Acid", (world, spot) -> {}).build();
        Subscription kindHandle = sky.addWeatherKind("mymod", 0, kind);

        assertThat(sky.weatherKinds("mymod")).singleElement().isEqualTo(kind);
        assertThat(entries.kinds().find("mymod:acid")).contains(kind);

        kindHandle.close();

        assertThat(sky.weatherKinds("mymod")).isEmpty();
        assertThat(entries.kinds().find("mymod:acid")).isEmpty();
    }

    @Test
    void addEventFromJsonReadsTheRealFormatAndIsRemovedOnClose() throws Exception {
        JsonSkyFiles skyFiles = new JsonSkyFiles(jsonFolder, new RecordingLog());
        SkyEntries jsonEntries = new SkyEntries(skyFiles, new RecordingLog(), new FakeClock());
        jsonEntries.start(new FakeSkyTables());
        SkyApi jsonSky = new SkyService(jsonEntries, null);

        SkyEventHandle handle = jsonSky.addEvent(
                "mymod", 0, "{ \"id\": \"mymod:stars\", \"name\": \"Falling stars\", \"when\": \"night\" }");

        assertThat(jsonEntries.events().find("mymod:stars")).isPresent();
        SkyEvent read = jsonEntries.events().find("mymod:stars").orElseThrow();
        assertThat(read.name()).isEqualTo("Falling stars");
        assertThat(read.when()).isEqualTo(SkyMoment.NIGHT);

        handle.close();

        assertThat(jsonEntries.events().find("mymod:stars")).isEmpty();
    }

    @Test
    void aBrokenJsonEventIsRefusedAndNamesTheWrongField() throws Exception {
        JsonSkyFiles skyFiles = new JsonSkyFiles(jsonFolder, new RecordingLog());
        SkyEntries jsonEntries = new SkyEntries(skyFiles, new RecordingLog(), new FakeClock());
        SkyApi jsonSky = new SkyService(jsonEntries, null);

        assertThatThrownBy(() -> jsonSky.addEvent(
                        "mymod", 0, "{ \"id\": \"mymod:bad\", \"name\": \"Bad\", \"when\": \"night\", \"chanse\": 1 }"))
                .isInstanceOf(IllegalArgumentException.class)
                .message()
                .contains("chanse");
    }

    @Test
    void theAdminsFilesAreReadAtTheStartAndAgainOnReload() {
        files.events = List.of(new EntryChange<>("stars.json", "test:stars", before -> STARS));
        files.seasons = List.of(new EntryChange<>("wet.json", "test:wet_and_dry", before -> WET_AND_DRY));
        start();
        assertThat(entries.events().find("test:stars")).isPresent();
        assertThat(entries.seasons().find("test:wet_and_dry")).isPresent();

        files.events = List.of();
        files.seasons = List.of();
        entries.reload();

        assertThat(entries.events().find("test:stars")).isEmpty();
        assertThat(entries.seasons().find("test:wet_and_dry")).isEmpty();
    }

    @Test
    void afterTheShutdownNothingOfOursIsLeft() {
        start();
        assertThat(tables.events.entries).isNotEmpty();
        assertThat(tables.seasons.entries).isNotEmpty();

        module.shutdown();

        assertThat(tables.events.entries).isEmpty();
        assertThat(tables.seasons.entries).isEmpty();
    }

    @Test
    void withoutTheTablesTheListsStayEmpty() {
        start(Optional.empty());

        assertThat(entries.events().all()).isEmpty();
        assertThat(entries.seasons().all()).isEmpty();
    }

    @Test
    void whenTheServerHasStartedTheFilesAreJudged() {
        RecordingLog log = new RecordingLog();
        SkyEntries own = new SkyEntries(files, log, new FakeClock());
        SkyModule ours = new SkyModule(own);
        files.events = List.of(new EntryChange<>("c.json", "test:gone", before -> null));
        ModuleContext context = context(Optional.of(tables));
        ours.setup(context);
        ours.start(context);
        assertThat(log.lines).isEmpty();

        events.publish(new ServerStarted());

        assertThat(log.lines).singleElement().asString().contains("c.json");
    }

    @Test
    void anEclipseIsShownBeforeATornadoThatIsDueAtTheSameTime() {
        start();
        net.ofatech.multiversaltale.domain.model.sky.SkyModel model =
                new net.ofatech.multiversaltale.domain.model.sky.SkyModel(
                        new net.ofatech.multiversaltale.domain.model.sky.SkyRules(
                                net.ofatech.multiversaltale.domain.model.sky.Month.FIVE,
                                false,
                                java.util.OptionalInt.empty(),
                                net.ofatech.multiversaltale.domain.model.sky.EclipseRate.OFTEN),
                        Optional.of(new net.ofatech.multiversaltale.domain.model.sky.EclipseLimits(
                                1.474, 0.946, 0.428, 5.145, 0.267, 0.259)));
        var eclipse = model.nextEclipse(net.ofatech.multiversaltale.domain.model.sky.EclipseKind.SOLAR, 0)
                .orElseThrow();
        SkyEvent ours = entries.events().find("multiversaltale:solar_eclipse").orElseThrow();
        SkyEvent tornado = net.ofatech.multiversaltale.fakes.TestPlaces.all().all().stream()
                .filter(place -> place.id().equals("test:green"))
                .map(place -> new net.ofatech.multiversaltale.domain.model.sky.PlanetWeather(
                                net.ofatech.multiversaltale.domain.model.sky.PlanetWeather.TORNADO,
                                1,
                                7 * 1440,
                                1,
                                Optional.empty())
                        .event(place)
                        .orElseThrow())
                .findFirst()
                .orElseThrow();
        SkyEvent tornadoHere = new SkyEvent(
                "test:tornado",
                tornado.name(),
                SkyMoment.ANY_TIME,
                1,
                Set.of(SkyEvent.MAIN_WORLD),
                7 * 1440,
                Optional.of("Tornado_Weather"),
                tornado.rank(),
                true);
        var agenda = new net.ofatech.multiversaltale.domain.model.sky.SkyAgenda(model, List.of(tornadoHere, ours), 7);

        assertThat(agenda.running(SkyEvent.MAIN_WORLD, eclipse.middle()))
                .extracting(found -> found.event().id())
                .containsExactly("multiversaltale:solar_eclipse", "test:tornado");
    }

    @Test
    void anAdminCanSwitchOffEveryEventAndEverySetAndNoneOfOursComesBack() {
        start();
        files.events = entries.events().all().stream()
                .map(event -> new EntryChange<SkyEvent>(event.id() + ".json", event.id(), before -> null))
                .toList();
        files.seasons = entries.seasons().all().stream()
                .map(set -> new EntryChange<SeasonSet>(set.id() + ".json", set.id(), before -> null))
                .toList();

        assertThat(entries.reload()).isEmpty();

        assertThat(entries.events().all()).isEmpty();
        assertThat(entries.seasons().all()).isEmpty();
        assertThat(sky.season("default")).isEmpty();
        assertThat(sky.next("default", "multiversaltale:solar_eclipse")).isEmpty();
    }

    private void start() {
        start(Optional.of(tables));
    }

    private void start(Optional<SkyTables> found) {
        ModuleContext context = context(found);
        module.setup(context);
        module.start(context);
    }

    private ModuleContext context(Optional<SkyTables> found) {
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return found.filter(capability::isInstance).map(capability::cast);
            }
        };
        return new ModuleContext(capabilities, null, events, null, new RecordingLog());
    }

    private static SkyEvent eclipse(String name, SkyMoment when, String place, String weather) {
        return new SkyEvent(
                "multiversaltale:" + name,
                "multiversaltale.sky." + name,
                when,
                1,
                Set.of(place),
                0,
                Optional.of(weather),
                100,
                true);
    }

    private static final class Tables implements SkyTables {

        private final Table<SkyEvent> events = new Table<>(SkyEvent::id);
        private final Table<SeasonSet> seasons = new Table<>(SeasonSet::id);

        @Override
        public EntryTable<SkyEvent> events() {
            return events;
        }

        @Override
        public EntryTable<SeasonSet> seasons() {
            return seasons;
        }
    }

    private static final class Table<T> implements EntryTable<T> {

        private final Map<String, T> entries = new TreeMap<>();
        private final List<String> puts = new ArrayList<>();
        private final Function<T, String> id;

        private Table(Function<T, String> id) {
            this.id = id;
        }

        @Override
        public Subscription put(String modId, int priority, T entry) {
            puts.add(modId + " " + id.apply(entry) + " " + priority);
            entries.put(id.apply(entry), entry);
            return () -> entries.remove(id.apply(entry));
        }

        @Override
        public Collection<T> all() {
            return entries.values();
        }
    }

    @Test
    void aFailedHandOverLeavesNothingBehindAndCanBeTriedAgain() {
        net.ofatech.multiversaltale.fakes.FakeSkyTables shared = new net.ofatech.multiversaltale.fakes.FakeSkyTables();
        entries.events()
                .add(
                        "test",
                        0,
                        SkyEvent.builder("test:a", "test:a", SkyMoment.NIGHT).build());
        shared.seasonsFailOnce = true;

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> entries.start(shared))
                .isInstanceOf(IllegalStateException.class);
        assertThat(shared.events().all()).isEmpty();

        entries.start(shared);
        assertThat(shared.events().all()).extracting(SkyEvent::id).contains("test:a");
    }
}
