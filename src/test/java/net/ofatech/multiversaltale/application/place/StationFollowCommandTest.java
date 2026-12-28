package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntPredicate;
import net.ofatech.multiversaltale.application.place.StationsTest.Claims;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.Hits;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.LinkPreview;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSender;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlayers;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@link StationCommand} follow verbs run through the real command entry, plus the page control ({@link StationModule}). */
class StationFollowCommandTest {

    private static final LocalDateTime START = LocalDateTime.of(1, 3, 20, 12, 0);
    private static final double DAY = 2880;
    private static final String STAR = "test:star";
    private static final String MOON = "multiversaltale:moon";

    @TempDir
    Path folder;

    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakePlayers players = new FakePlayers();
    private final FakeMessenger messenger = new FakeMessenger();
    private final List<Station> saved = new ArrayList<>();
    private final List<String> fromMods = new ArrayList<>();
    private SpaceAreas areas;
    private StationHits hits;
    private PlayerId ana;
    private String openSpace;
    private Rooms rooms;
    private FakeClock clock;
    private final Map<String, HitNotes> notes = new HashMap<>();
    private final RecordingLog log = new RecordingLog();
    private Stations stations;

    private PlayerId ana() {
        if (ana == null) {
            ana = players.join("Ana").id();
        }
        return ana;
    }

    private void build() throws Exception {
        if (areas != null) {
            return;
        }
        PlaceCatalog catalog =
                new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load(fromMods, Set.of(), true);
        Places places = Places.withoutOwners(() -> catalog);
        openSpace = places.get(Stations.OPEN_SPACE).orElseThrow().worldName();
        clocks.main = START;
        areas = new SpaceAreas(
                places, new NoMovers(), new OneWorldLayouts(folder, new RecordingLog()), clocks, new RecordingLog());
        areas.build(Optional.of(new SkyRules(Month.REAL, false, OptionalInt.empty(), EclipseRate.REAL)));
    }

    private void start(Station station) throws Exception {
        build();
        saved.add(station);
        Places places = Places.withoutOwners(
                () -> new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load(fromMods, Set.of(), true));
        clock = new FakeClock();
        rooms = new Rooms(places, clock, Runnable::run);
        stations = new Stations(
                new StationStore() {
                    @Override
                    public List<Station> all() {
                        return saved;
                    }

                    @Override
                    public boolean readable() {
                        return true;
                    }

                    @Override
                    public int skipSpot(IntPredicate fits) {
                        return StationStore.FULL;
                    }

                    @Override
                    public OptionalInt takeSpot(IntPredicate fits) {
                        return OptionalInt.empty();
                    }

                    @Override
                    public boolean save(Station changed) {
                        saved.replaceAll(old -> old.id().equals(changed.id()) ? changed : old);
                        return true;
                    }

                    @Override
                    public boolean saveAll(List<Station> changed) {
                        changed.forEach(this::save);
                        return true;
                    }

                    @Override
                    public boolean remove(String id) {
                        return false;
                    }

                    @Override
                    public Optional<HitNotes> hitNotes(String station) {
                        return Optional.ofNullable(notes.get(station));
                    }

                    @Override
                    public void note(String station, HitNotes noted) {
                        notes.put(station, noted);
                    }

                    @Override
                    public void remember(PlayerId player, String name) {}

                    @Override
                    public Optional<String> name(PlayerId player) {
                        return Optional.empty();
                    }
                },
                null,
                null,
                places,
                null,
                (player, permission) -> false,
                new RecordingLog(),
                null,
                areas,
                rooms);
        stations.use(player -> false, null, new Claims(), hits);
        restart(places);
    }

    private void restart(Places places) {
        hits = new StationHits(
                stations,
                areas,
                places,
                clocks,
                players,
                messenger,
                (player, key) -> key.endsWith("name") ? key : key + " {station} {body} {time}",
                log);
        hits.background = Runnable::run;
    }

    private List<String> told() {
        return messenger.sent.stream().map(m -> m.text()).toList();
    }

    private StationCommand command() {
        return new StationCommand(
                new StationModule(
                        stations,
                        null,
                        null,
                        places(),
                        null,
                        players,
                        (player, key) -> key,
                        null,
                        messenger,
                        StationsTest.ghost(false),
                        areas,
                        hits,
                        links(),
                        rooms,
                        clock),
                players);
    }

    private CommandContext context(String line) {
        return new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(new PlayerInfo(ana(), "Ana"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of(line);
            }
        };
    }

    private String say(StationCommand command, String line) {
        return command.execute(context(line)).value().text().orElse("");
    }

    private Places places() {
        return Places.withoutOwners(
                () -> new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load(fromMods, Set.of(), true));
    }

    private StationLinks links() {
        StationLinks links = new StationLinks(stations, areas, hits, places(), clocks);
        links.background = Runnable::run;
        return links;
    }

    private StationService api() {
        return new StationService(stations, links(), null);
    }

    private void withAStar() {
        fromMods.add("""
                { "id": "test:star", "name": "test.star", "place": false,
                  "radius": { "value": 1000, "unit": "km", "rule": "test" },
                  "luminosity": { "value": 3.828e26, "unit": "W", "rule": "test" },
                  "orbit": { "around": "multiversaltale:sun",
                    "distance": { "value": 1.496e8, "unit": "km", "rule": "test" },
                    "period": { "value": 365.256, "unit": "earth days", "rule": "test" } } }
                """);
    }

    private Station moonLinked() {
        return new Station("a", 0, "Home", ana(), Set.of(), Station.State.OPEN, "c", MOON);
    }

    @Test
    void theCommandListsTheBodiesTheStationCanFollow() throws Exception {
        start(moonLinked());
        assertThat(say(command(), "follow")).contains("moon").contains("earth");
    }

    @Test
    void theCommandPreviewsFollowingABody() throws Exception {
        start(moonLinked());
        assertThat(say(command(), "follow moon")).contains("follow.preview");
    }

    @Test
    void theCommandConfirmsFollowingABody() throws Exception {
        // A station following the moon can be told to follow nothing again.
        start(moonLinked());
        StationCommand command = command();
        say(command, "follow none confirm");
        assertThat(saved.getFirst().link()).isEqualTo("");
    }

    @Test
    void otherModsMakeAStationFollowABodyThroughTheApi() throws Exception {
        start(moonLinked());
        assertThat(api().follow(ana(), "a", "multiversaltale:earth").isSuccess())
                .isTrue();
        assertThat(saved.getFirst().link()).isEqualTo("multiversaltale:earth");
    }

    @Test
    void theStationOwnerSeesTheBodiesToFollow() throws Exception {
        start(moonLinked());
        assertThat(api().linkChoices(ana(), "a").isSuccess()).isTrue();
        assertThat(api().linkChoices(ana(), "a").value()).isNotEmpty();
    }

    @Test
    void aStationCanPreviewFollowingAMoonThroughTheLinks() throws Exception {
        start(moonLinked());
        var earth =
                api().previewLink(ana(), "a", "multiversaltale:earth").join().value();
        var still = api().previewLink(ana(), "a", "").join().value();

        assertThat(earth.body()).isEqualTo("multiversaltale:earth");
        assertThat(earth.sunlight()).isCloseTo(1399.77, within(0.01));
        assertThat(earth.warmth()).isEqualTo(LinkPreview.Warmth.COLD);
        assertThat(earth.hit()).isEmpty();
        assertThat(still.body()).isEmpty();
        assertThat(still.sunlight()).isCloseTo(1653.82, within(0.01));
    }

    @Test
    void theCommandRefusesToFollowDuringAHit() throws Exception {
        // A still station with an announced hit covering it: following is locked then.
        build();
        Vec middle = new Vec(0, 64, 0);
        Station still = new Station("a", 0, "Home", ana(), Set.of(), Station.State.OPEN, "c", "")
                .following("", Optional.of(middle));
        start(still);
        StationCommand command = command();
        double now = SkyModel.days(START);
        stations.note(
                still.id(), new HitNotes(middle, List.of(new Hits.Hit("multiversaltale:earth", now, now + 1)), null));
        clocks.main = START;
        hits.check();
        assertThat(hits.held(still)).isTrue();
        assertThat(say(command, "follow moon confirm")).contains("locked");
        assertThat(saved.getFirst().link()).isEqualTo("");
    }

    @Test
    void theCommandRefusesAMemberWhoIsNotTheOwner() throws Exception {
        start(ownedByAnother());
        assertThat(say(command(), "follow none confirm")).isEqualTo("multiversaltale.station.none");
        assertThat(saved.getFirst().link()).isEqualTo(MOON);
    }

    @Test
    void thePageControlRefusesAMemberWhoIsNotTheOwner() throws Exception {
        start(ownedByAnother());
        StationModule module = new StationModule(
                stations,
                null,
                null,
                places(),
                null,
                players,
                (player, key) -> key,
                null,
                messenger,
                StationsTest.ghost(false),
                areas,
                hits,
                links(),
                rooms,
                clock);
        module.follow(ana(), "a", "");
        assertThat(saved.getFirst().link()).isEqualTo(MOON);
    }

    @Test
    void aMemberWhoIsNotTheOwnerSeesNoList() throws Exception {
        start(ownedByAnother());
        assertThat(links().choices(ana(), "a").isFailure()).isTrue();
    }

    @Test
    void theStationItselfRefusesAFollowFromAMember() throws Exception {
        start(ownedByAnother());
        assertThat(stations.follow(ana(), "a", now -> net.ofatech.multiversaltale.domain.result.Result.success(now))
                        .isFailure())
                .isTrue();
    }

    private Station ownedByAnother() {
        PlayerId bo = PlayerId.of(java.util.UUID.randomUUID());
        return new Station("a", 0, "Home", bo, Set.of(ana()), Station.State.OPEN, "c", MOON);
    }

    @Test
    void theCommandRefusesToFollowAStar() throws Exception {
        withAStar();
        start(moonLinked());
        assertThat(say(command(), "follow")).doesNotContain("star");
        assertThat(say(command(), "follow star confirm")).contains("notoffered");
        assertThat(saved.getFirst().link()).isEqualTo(MOON);
    }

    @Test
    void thePageControlListsPreviewsAndFollows() throws Exception {
        start(moonLinked());
        StationModule module = new StationModule(
                stations,
                null,
                null,
                places(),
                null,
                players,
                (player, key) -> key,
                null,
                messenger,
                StationsTest.ghost(false),
                areas,
                hits,
                links(),
                rooms,
                clock);
        assertThat(module.follows(ana(), "a")).containsKey(MOON);
        assertThat(module.follows(ana(), "a")).containsEntry("", "multiversaltale.station.follow.nothing");
        module.follow(ana(), "a", MOON);
        assertThat(saved.getFirst().link()).isEqualTo(MOON);
    }
}
