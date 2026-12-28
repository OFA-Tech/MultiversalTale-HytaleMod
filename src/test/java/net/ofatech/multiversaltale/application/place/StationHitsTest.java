package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.Hits;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.LinkChoice;
import net.ofatech.multiversaltale.domain.model.station.LinkPreview;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSender;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlayers;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonStationStore;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StationHitsTest {

    private static final String EARTH = "multiversaltale:earth";
    private static final LocalDateTime START = LocalDateTime.of(1, 3, 20, 12, 0);
    /** Real seconds of one day. */
    private static final double DAY = 2880;

    @TempDir
    Path folder;

    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final FakePlayers players = new FakePlayers();
    private final FakeMessenger messenger = new FakeMessenger();
    private final List<Station> saved = new ArrayList<>();
    private SpaceAreas areas;
    private StationHits hits;
    private PlayerId ana;
    private String openSpace;
    private Rooms rooms;
    private FakeClock clock;
    /** Days from the start at which the Earth is where the station stands. */
    private static final double THERE = 40;

    private final Map<String, HitNotes> notes = new HashMap<>();
    private final RecordingLog log = new RecordingLog();
    private Stations stations;

    @Test
    void aHitSuspendsGravityAndRequiresNewPowerAfterward() throws Exception {
        start(still());
        at(0);
        at(THERE - 0.6);
        Station station = saved.getFirst();
        Spot block = stations.arrival(station).orElseThrow();
        var clock = new FakeClock();
        var gravity = new StationGravity(stations, hits, null, null, null, clock, null);
        gravity.load(block, true);
        gravity.power(true, true);
        assertThat(gravity.wants(block)).isEqualTo(100);
        gravity.delivered(block, 100);
        assertThat(gravity.covering(block)).isEqualTo(station.id());
        at(THERE);
        gravity.tick(block.world());
        assertThat(gravity.covering(block)).isNull();
        assertThat(gravity.wants(block)).isZero();
        at(THERE + 1);
        gravity.delivered(block, 100);
        assertThat(gravity.covering(block)).isNull();
        assertThat(gravity.wants(block)).isEqualTo(100);
        gravity.delivered(block, 100);
        assertThat(gravity.covering(block)).isEqualTo(station.id());
    }

    @Test
    void aStillStationIsWarnedThenClosedThenOpenAgain() throws Exception {
        start(still());
        at(0);

        at(THERE - 0.6);
        assertThat(told()).hasSize(1).first().asString().contains("hit.warn", "earth");
        at(THERE - 0.5);
        assertThat(told()).hasSize(1);
        assertThat(hits.covering(saved.getFirst())).isEmpty();
        double from = firstCovered();
        at(from - 30 / DAY);
        assertThat(told()).hasSize(2);

        at(THERE);
        assertThat(hits.covering(saved.getFirst())).isPresent();
        assertThat(told()).hasSize(3).last().asString().contains("hit.closed");
        at(THERE + 0.001);
        assertThat(told()).hasSize(3);

        // Also before anything has looked again.
        clocks.main = START.plusDays((long) THERE + 1);
        assertThat(hits.covering(saved.getFirst())).isEmpty();

        at(THERE + 1);
        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).hasSize(4).last().asString().contains("hit.open");
    }

    @Test
    void aStationThatGoesWithABodyIsNeverCovered() throws Exception {
        start(new Station("a", 0, "Home", ana(), Set.of(), Station.State.OPEN, "c", "multiversaltale:moon"));

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).isEmpty();
    }

    @Test
    void theStartedModuleLetsTheAdminSwitchHitsOff() throws Exception {
        start(still());
        var settings = new net.ofatech.multiversaltale.fakes.FakePlaceSettings();
        settings.stationHits = false;
        StationModule module = new StationModule(
                stations,
                null,
                null,
                places(),
                new net.ofatech.multiversaltale.application.place.DriftModule(places(), null, null, null),
                null,
                (player, key) -> key,
                turn -> {},
                messenger,
                StationsTest.ghost(false),
                areas,
                hits,
                links(),
                rooms,
                clock);
        net.ofatech.multiversaltale.domain.ports.platform.Capabilities capabilities =
                new net.ofatech.multiversaltale.domain.ports.platform.Capabilities() {
                    @Override
                    public <T> Optional<T> find(Class<T> capability) {
                        return capability == net.ofatech.multiversaltale.domain.ports.config.PlaceSettings.class
                                ? Optional.of(capability.cast(settings))
                                : Optional.empty();
                    }
                };

        module.start(new net.ofatech.multiversaltale.application.component.ModuleContext(
                capabilities, null, new net.ofatech.multiversaltale.application.event.DomainEventBus(log), null, log));
        at(0);
        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
    }

    @Test
    void nothingClosesWhenHitsAreOff() throws Exception {
        start(still());
        hits.use(() -> false);

        at(0);
        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).isEmpty();
    }

    @Test
    void somebodyOnItsDeckIsSentBesideTheBodyAndItsItemsAreKeptUntilItOpens() throws Exception {
        start(still());
        at(0);
        Spot deck = new Spot(openSpace, StationGrid.x(0), 64, StationGrid.z(0));
        areas.bar(feet -> hits.closedAt(feet).flatMap(hits::covering).flatMap(hit -> areas.outTo(hit.body())));
        at(THERE - 0.6);
        assertThat(areas.step(ana, deck, 0.05)).isEmpty();
        assertThat(hits.closedFor(deck)).isEmpty();

        at(THERE);

        SpaceAreas.Step step = areas.step(ana, deck, 0.05).orElseThrow();
        assertThat(step.to()).isEqualTo(areas.outTo(EARTH).orElseThrow().to());
        assertThat(step.kind()).isEqualTo(SpaceAreas.Step.Kind.MOVE);
        double left = hits.closedFor(deck).orElseThrow();
        assertThat(left).isPositive();
        at(THERE + left / DAY - 2 / DAY);
        assertThat(hits.closedFor(deck)).isPresent();
        at(THERE + left / DAY + 2 / DAY);
        assertThat(hits.closedFor(deck)).isEmpty();
    }

    @Test
    void aMicroPlanetClosureMovesBesideTheNearestBodyNotTheMoon() throws Exception {
        start(inTheLane(111));
        saved.add(rock());
        at(0);
        Station station = saved.getFirst();
        Spot deck = new Spot(openSpace, StationGrid.x(0), 64, StationGrid.z(0));
        areas.bar(feet ->
                hits.closedAt(feet).flatMap(s -> hits.covering(s).flatMap(h -> areas.outTo(hits.movedOutBody(s, h)))));
        at(THERE - 0.6);
        assertThat(areas.step(ana, deck, 0.05)).isEmpty();
        assertThat(hits.closedFor(deck)).isEmpty();

        at(THERE);

        assertThat(hits.covering(station)).isPresent();
        Hits.Hit hit = hits.covering(station).orElseThrow();
        SpaceAreas.Step step = areas.step(ana, deck, 0.05).orElseThrow();
        OpenSpace space = areas.space().orElseThrow();
        double now = SkyModel.days(clocks.main);
        String nearest = space.nearestFirst(station.still().orElseThrow(), now).stream()
                .filter(space.areas()::contains)
                .findFirst()
                .orElse(OpenSpace.HOME);
        assertThat(nearest).isNotEqualTo(OpenSpace.HOME);
        assertThat(step.to()).isEqualTo(areas.outTo(nearest).orElseThrow().to());
        assertThat(step.to()).isNotEqualTo(areas.outTo(hit.body()).orElseThrow().to());
    }

    @Test
    void aPlanetHitStillMovesBesideThatBody() throws Exception {
        start(still());
        at(0);
        at(THERE);
        Station station = saved.getFirst();
        Hits.Hit hit = hits.covering(station).orElseThrow();
        assertThat(hit.body()).isEqualTo(EARTH);
        assertThat(hits.movedOutBody(station, hit)).isEqualTo(EARTH);
    }

    @Test
    void aMicroPlanetHitMovesBesideTheNearestArrivableBody() throws Exception {
        start(inTheLane(111));
        saved.add(rock());
        at(0);
        at(THERE);
        Station station = saved.getFirst();
        Hits.Hit hit = hits.covering(station).orElseThrow();
        assertThat(stations.microPlanet(hit.body())).isPresent();
        OpenSpace space = areas.space().orElseThrow();
        double now = SkyModel.days(clocks.main);
        String nearest = space.nearestFirst(station.still().orElseThrow(), now).stream()
                .filter(space.areas()::contains)
                .findFirst()
                .orElse(OpenSpace.HOME);
        assertThat(hits.movedOutBody(station, hit)).isEqualTo(nearest);
    }

    @Test
    void theNearestBodyIsMeasuredWhenTheStationClosesNotWhenSomebodyIsMoved() throws Exception {
        start(inTheLane(111));
        saved.add(rock());
        at(0);
        at(THERE);
        Station station = saved.getFirst();
        Hits.Hit hit = hits.covering(station).orElseThrow();
        OpenSpace space = areas.space().orElseThrow();
        Vec spot = station.still().orElseThrow();
        String now = space.nearestArrivable(spot, SkyModel.days(clocks.main)).orElseThrow();
        double other = IntStream.range(1, 4_000)
                .mapToDouble(later -> hit.from() + later)
                .filter(day -> !space.nearestArrivable(spot, day).orElseThrow().equals(now))
                .findFirst()
                .orElseThrow();

        assertThat(hits.movedOutBody(station, new Hits.Hit(hit.body(), other, other + 1)))
                .isEqualTo(space.nearestArrivable(spot, other).orElseThrow());
    }

    @Test
    void aMicroPlanetHitWithNoKnownPlaceLandsBesideTheMoon() throws Exception {
        start(inTheLane(111));
        saved.add(rock());
        at(0);
        at(THERE);
        Station station = saved.getFirst();
        Hits.Hit hit = hits.covering(station).orElseThrow();
        Station nowhere = new Station("z", 0, "Nowhere", ana(), Set.of(), Station.State.OPEN, "c", "");
        assertThat(hits.movedOutBody(nowhere, hit)).isEqualTo(OpenSpace.HOME);
    }

    @Test
    void whoJoinsIsToldAboutTheirClosedStation() throws Exception {
        start(still());
        at(0);
        at(THERE);
        messenger.sent.clear();

        hits.joined(ana);
        hits.joined(PlayerId.of(java.util.UUID.randomUUID()));

        assertThat(messenger.sent).hasSize(1).first().satisfies(sent -> {
            assertThat(sent.to()).isEqualTo(ana);
            assertThat(sent.text()).contains("hit.closed");
        });
    }

    @Test
    void aStillSpotIsSavedWithItsStation() {
        JsonStationStore store = new JsonStationStore(folder, new RecordingLog());
        Station station = new Station(
                "a",
                0,
                "Home",
                ana(),
                Set.of(),
                Station.State.OPEN,
                "c",
                "",
                Optional.of(new Vec(1.5, 0, -2)),
                false,
                Optional.empty());
        store.save(station);
        HitNotes noted = new HitNotes(new Vec(1.5, 0, -2), List.of(new Hits.Hit(EARTH, 3, 4)), EARTH);
        store.note("a", noted);
        assertThat(new JsonStationStore(folder, new RecordingLog()).hitNotes("a"))
                .contains(noted);

        assertThat(new JsonStationStore(folder, new RecordingLog()).all()).containsExactly(station);
    }

    private OpenSpace.Lane innerLane() throws Exception {
        build();
        return areas.space().orElseThrow().lanes().getFirst();
    }

    private Station rock() throws Exception {
        OpenSpace.Lane lane = innerLane();
        return new Station(
                "m",
                1,
                "Rock",
                PlayerId.of(java.util.UUID.randomUUID()),
                Set.of(),
                Station.State.OPEN,
                "d",
                "",
                Optional.empty(),
                true,
                Optional.of(lane.id()),
                OptionalDouble.of(lane.distanceKm()),
                0L);
    }

    /** A still station this far outward of where the micro-planet is at {@link #THERE}. */
    private Station inTheLane(double aside) throws Exception {
        OpenSpace.Lane lane = innerLane();
        Vec on = areas.space()
                .orElseThrow()
                .laneSpot(Optional.empty(), OptionalDouble.of(lane.distanceKm()), SkyModel.days(START) + THERE)
                .orElseThrow();
        Vec spot = on.times(1 + aside / on.length());
        return still().following("", Optional.of(spot));
    }

    private void undoRock() {
        saved.set(1, saved.get(1).withMicroPlanet(false));
    }

    @Test
    void aMicroPlanetClosesAStationInItsLaneWhileItPasses() throws Exception {
        start(inTheLane(111));
        saved.add(rock());
        at(0);

        at(THERE - 0.6);
        assertThat(told()).hasSize(1).first().asString().contains("hit.warn", "Rock");
        at(THERE);
        assertThat(hits.covering(saved.getFirst())).isPresent();
        assertThat(hits.covering(saved.get(1))).isEmpty();
        assertThat(told()).last().asString().contains("hit.closed", "Rock");
        at(THERE + 1);
        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).last().asString().contains("hit.open");
    }

    @Test
    void aStationJustOutsideAMicroPlanetsReachStaysOpen() throws Exception {
        start(inTheLane(113));
        saved.add(rock());
        at(0);

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).isEmpty();
    }

    @Test
    void aMicroPlanetMadeAfterALookIsFound() throws Exception {
        start(inTheLane(0));
        at(0);
        saved.add(rock());
        at(1);

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isPresent();
    }

    @Test
    void aMicroPlanetMadeTooLateToWarnOfPassesWithoutClosing() throws Exception {
        start(inTheLane(0));
        at(0);
        at(THERE - 5);
        saved.add(rock());
        at(THERE - 4);

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).hasSize(1).first().asString().contains("hit.passed", "Rock");
    }

    @Test
    void anUndoneMicroPlanetNoLongerClosesOrHoldsAnything() throws Exception {
        start(inTheLane(0));
        saved.add(rock());
        at(0);
        at(THERE - 0.6);
        assertThat(hits.held(saved.getFirst())).isTrue();

        undoRock();
        at(THERE - 0.5);

        assertThat(hits.held(saved.getFirst())).isFalse();
        assertThat(hits.notice(ana, saved.getFirst())).isEmpty();
        at(THERE);
        assertThat(hits.covering(saved.getFirst())).isEmpty();
    }

    @Test
    void aStationOpensWhenTheMicroPlanetClosingItIsUndone() throws Exception {
        start(inTheLane(0));
        saved.add(rock());
        at(0);
        at(THERE);

        undoRock();
        at(THERE + 0.001);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).last().asString().contains("hit.open");
    }

    @Test
    void aRestartForgetsAMicroPlanetThatIsGone() throws Exception {
        start(inTheLane(0));
        saved.add(rock());
        at(0);
        undoRock();
        restart(places());

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
    }

    @Test
    void aLateHitNeverMovesAnAnnouncedOneEarlier() throws Exception {
        start(still());
        double base = SkyModel.days(START);
        Hits.Hit[] next = {new Hits.Hit(EARTH, base + 40, base + 41)};
        hits.search = (space, lanes, spot, from, until) ->
                Optional.ofNullable(next[0]).filter(hit -> from < hit.to() && hit.from() <= until);
        at(0);
        next[0] = new Hits.Hit("m", base + 10, base + 41);
        saved.add(rock());
        at(5);

        at(20);
        assertThat(hits.covering(saved.getFirst())).isEmpty();
        at(40.5);
        assertThat(hits.covering(saved.getFirst())).isPresent();
    }

    @Test
    void theLinkPreviewCountsAMicroPlanetAmongWhatHitsAStationStayingStill() throws Exception {
        start(inTheLane(0));
        saved.add(rock());
        clocks.main = START.plusDays((long) THERE - 35);

        assertThat(links().preview(ana, "a", "").join().value().hit())
                .map(LinkPreview.NextHit::body)
                .contains("m");
    }

    @Test
    void aClosedMicroPlanetHitsNothing() throws Exception {
        start(inTheLane(0));
        saved.add(rock().withState(Station.State.CLOSED));
        at(0);

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).isEmpty();
    }

    @Test
    void aPassingAlreadyToldIsNotToldAgainWhenAnotherMicroPlanetAppears() throws Exception {
        start(inTheLane(0));
        at(0);
        at(THERE - 5);
        saved.add(rock());
        at(THERE - 4);
        at(THERE);
        OpenSpace.Lane far = areas.space().orElseThrow().lanes().getLast();
        saved.add(new Station(
                "n",
                2,
                "Pebble",
                PlayerId.of(java.util.UUID.randomUUID()),
                Set.of(),
                Station.State.OPEN,
                "e",
                "",
                Optional.empty(),
                true,
                Optional.of(far.id()),
                OptionalDouble.of(far.distanceKm()),
                0L));

        at(THERE + 0.001);

        assertThat(told()).hasSize(1);
    }

    @Test
    void aLookStartedBeforeAnUndoIsDropped() throws Exception {
        start(inTheLane(0));
        saved.add(rock());
        List<Runnable> waiting = new ArrayList<>();
        hits.background = waiting::add;
        at(0);
        undoRock();
        at(1);
        waiting.removeFirst().run();
        hits.background = Runnable::run;

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
    }

    @Test
    void anUndoneMicroPlanetLeavesNoTraceOnAHitThatOverlappedIt() throws Exception {
        start(still());
        double base = SkyModel.days(START);
        Hits.Hit[] next = {new Hits.Hit("m", base + 40, base + 44)};
        hits.search = (space, lanes, spot, from, until) ->
                Optional.ofNullable(next[0]).filter(hit -> from < hit.to() && hit.from() <= until);
        saved.add(rock());
        at(0);
        next[0] = new Hits.Hit(EARTH, base + 42, base + 43);
        undoRock();

        at(40.5);
        assertThat(hits.covering(saved.getFirst())).isEmpty();
        at(42.5);
        assertThat(hits.covering(saved.getFirst())).map(Hits.Hit::body).contains(EARTH);
    }

    private PlayerId ana() {
        if (ana == null) {
            ana = players.join("Ana").id();
        }
        return ana;
    }

    private Station still() throws Exception {
        build();
        double day = SkyModel.days(START) + THERE;
        Vec spot = areas.space().orElseThrow().at(EARTH, day).orElseThrow();
        return new Station(
                "a",
                0,
                "Home",
                ana(),
                Set.of(),
                Station.State.OPEN,
                "c",
                "",
                Optional.of(spot),
                false,
                Optional.empty());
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
                        return FULL;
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
        stations.use(player -> false, null, new StationsTest.Claims());
        restart(places);
    }

    /** A new watcher over the same saved stations, as after the server starts again. */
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

    @Test
    void theEndOfAHitIsFollowedPastWhereItWasLookedFor() throws Exception {
        build();
        OpenSpace space = areas.space().orElseThrow();
        double day = SkyModel.days(START) + THERE;
        Vec spot = space.at(EARTH, day).orElseThrow();
        Hits.Hit whole = Hits.next(space, space.canHit(Optional.empty()), d -> spot, day - 1, day + 1, 0.005)
                .orElseThrow();

        Hits.Hit cut = Hits.next(space, space.canHit(Optional.empty()), d -> spot, day - 1, whole.from() + 0.001, 0.005)
                .orElseThrow();

        assertThat(cut.to()).isGreaterThan(whole.from() + 0.1).isCloseTo(whole.to(), offset(1e-6));
    }

    @Test
    void aHitNobodyCouldBeWarnedOfDoesNotCloseAndTheOwnerIsTold() throws Exception {
        start(still());

        at(THERE - 0.5);
        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).hasSize(1).first().asString().contains("hit.passed", "earth");
    }

    @Test
    void anOwnerWhoWasAwayIsToldOnceOfTheBodyThatPassed() throws Exception {
        start(still());
        players.leave(ana);
        at(THERE - 0.5);
        at(THERE);
        assertThat(told()).isEmpty();
        players.join("Ana");

        hits.joined(ana);
        hits.joined(ana);

        assertThat(told()).hasSize(1).first().asString().contains("hit.passed");
    }

    @Test
    void anAnnouncedHitStillClosesAfterARestart() throws Exception {
        start(still());
        at(0);
        restart(places());

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isPresent();
        assertThat(told()).last().asString().contains("hit.closed");
    }

    @Test
    void aLookThatFailsIsLoggedOnceAndTriedAgainLater() throws Exception {
        start(still());
        StationHits.Search working = hits.search;
        int[] looks = {0};
        hits.search = (space, lanes, spot, from, until) -> {
            looks[0]++;
            throw new IllegalStateException("broken");
        };

        at(0);
        assertThat(looks[0]).isOne();
        at(StationHits.RETRY / DAY + 0.01);
        assertThat(looks[0]).isEqualTo(2);
        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);

        hits.search = working;
        at(1);
        at(THERE);
        assertThat(hits.covering(saved.getFirst())).isPresent();
    }

    @Test
    void aLookForTheSpotAStationHasLeftIsDropped() throws Exception {
        start(still());
        List<Runnable> waiting = new ArrayList<>();
        hits.background = waiting::add;
        at(0);
        Station moved = new Station(
                "a",
                0,
                "Home",
                ana(),
                Set.of(),
                Station.State.OPEN,
                "c",
                "",
                Optional.of(new Vec(9e6, 0, 9e6)),
                false,
                Optional.empty());
        saved.set(0, moved);
        at(0.1);

        waiting.forEach(Runnable::run);
        clocks.main = START.plusDays((long) THERE);

        assertThat(hits.covering(moved)).isEmpty();
        assertThat(notes).isEmpty();
    }

    private StationLinks links() {
        StationLinks links = new StationLinks(stations, areas, hits, places(), clocks);
        links.background = Runnable::run;
        return links;
    }

    private Station moonLinked() {
        return new Station("a", 0, "Home", ana(), Set.of(), Station.State.OPEN, "c", "multiversaltale:moon");
    }

    @Test
    void followingNothingWarnsClosesOpensAndHoldsTheChoiceMeanwhile() throws Exception {
        start(new Station("a", 0, "Home", ana(), Set.of(), Station.State.OPEN, "c", EARTH));
        // A day of the year on which the Earth, left behind, comes back over the spot much later.
        LinkPreview.NextHit next = null;
        for (int day = 0; next == null && day < 365; day++) {
            clocks.main = START.plusDays(day);
            next = links().preview(ana, "a", "")
                    .join()
                    .value()
                    .hit()
                    .filter(hit -> hit.inSeconds() > 32 * DAY)
                    .orElse(null);
        }
        double start = Duration.between(START, clocks.main).toDays();
        double from = start + next.inSeconds() / DAY;

        assertThat(links().follow(ana, "a", "").value().link()).isEmpty();
        assertThat(saved.getFirst().still()).isPresent();
        at(from - 31);
        assertThat(told()).isEmpty();
        assertThat(hits.held(saved.getFirst())).isFalse();
        at(from - 20);
        assertThat(hits.held(saved.getFirst())).isTrue();
        at(from - 0.6);
        assertThat(told()).isNotEmpty().first().asString().contains("hit.warn");
        assertThat(links().follow(ana, "a", EARTH).error().code()).isEqualTo("Station.Locked");
        assertThat(saved.getFirst().link()).isEmpty();

        restart(places());
        at(from + 60 / DAY);
        assertThat(hits.covering(saved.getFirst())).isPresent();
        assertThat(links().follow(ana, "a", EARTH).error().code()).isEqualTo("Station.Locked");

        at(from
                + hits.covering(saved.getFirst())
                        .map(hit -> hit.to() - hit.from())
                        .orElseThrow()
                + 120 / DAY);
        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).last().asString().contains("hit.open");
        String body = links().choices(ana, "a").value().getFirst().body();
        assertThat(links().follow(ana, "a", body).isSuccess()).isTrue();
        assertThat(saved.getFirst().link()).isEqualTo(body);
        assertThat(saved.getFirst().still()).isEmpty();
    }

    private static final String STAR = "test:star";

    private final List<String> fromMods = new ArrayList<>();

    private void withAStar() {
        fromMods.add("""
                { "id": "test:star", "name": "test.star", "place": false,
                  "radius": { "value": 695700, "unit": "km", "rule": "test" },
                  "luminosity": { "value": 3.828e26, "unit": "W", "rule": "test" },
                  "orbit": { "around": "multiversaltale:sun",
                    "distance": { "value": 2.0e8, "unit": "km", "rule": "test" },
                    "period": { "value": 900, "unit": "earth days", "rule": "test" } } }
                """);
    }

    private Station followingTheStar() {
        return new Station("a", 0, "Home", ana(), Set.of(), Station.State.OPEN, "c", STAR);
    }

    @Test
    void noStarIsOfferedToAStationNotEvenTheNearestOne() throws Exception {
        withAStar();
        build();
        OpenSpace space = areas.space().orElseThrow();
        Vec beside = space.stationSpot(STAR, SkyModel.days(START)).orElseThrow();
        start(new Station(
                "a",
                0,
                "Home",
                ana(),
                Set.of(),
                Station.State.OPEN,
                "c",
                "",
                Optional.of(beside),
                false,
                Optional.empty()));
        assertThat(space.nearest(beside, SkyModel.days(START))).contains(STAR);

        assertThat(links().choices(ana, "a").value())
                .hasSize(StationLinks.LISTED)
                .extracting(LinkChoice::body)
                .doesNotContain(STAR, Positions.SUN);
    }

    @Test
    void askingToFollowAStarIsRefusedWithThatReason() throws Exception {
        withAStar();
        start(moonLinked());

        for (String star : List.of(STAR, Positions.SUN)) {
            assertThat(links().follow(ana, "a", star).error().code()).isEqualTo("Station.Star");
            assertThat(links().preview(ana, "a", star).join().error().code()).isEqualTo("Station.Star");
        }
        assertThat(saved.getFirst()).isEqualTo(moonLinked());
    }

    @Test
    void aSavedLinkToAStarCountsAsNoneAlsoWhileHitsAreOff() throws Exception {
        withAStar();
        start(followingTheStar());
        hits.use(() -> false);
        Vec beside = areas.space()
                .orElseThrow()
                .stationSpot(STAR, SkyModel.days(START))
                .orElseThrow();
        clocks.main = START;
        Station making = new Station("b", 1, "New", ana(), Set.of(), Station.State.MAKING, "", STAR);
        saved.add(making);
        assertThat(links().choices(ana, "a").value())
                .extracting(LinkChoice::body)
                .doesNotContain(STAR);

        hits.check();

        assertThat(saved.get(1)).isEqualTo(making);
        assertThat(saved.getFirst().link()).isEmpty();
        assertThat(saved.getFirst().still()).contains(beside);
    }

    @Test
    void theFiveNearestAreOfferedNearestFirstAndOnlyToWhoManages() throws Exception {
        start(moonLinked());

        List<LinkChoice> choices = links().choices(ana, "a").value();

        assertThat(choices).hasSize(StationLinks.LISTED);
        assertThat(choices)
                .extracting(LinkChoice::body)
                .startsWith("multiversaltale:moon")
                .doesNotContain(Positions.SUN);
        assertThat(choices).extracting(LinkChoice::km).isSorted();
        PlayerId other = PlayerId.of(java.util.UUID.randomUUID());
        assertThat(links().choices(other, "a").error().code()).isEqualTo("Station.NotYours");
        assertThat(links().preview(other, "a", "").join().error().code()).isEqualTo("Station.NotYours");
        assertThat(links().follow(other, "a", "").error().code()).isEqualTo("Station.NotYours");
        assertThat(links().follow(ana, "a", "multiversaltale:pluto").error().code())
                .isEqualTo("Station.NotOffered");
        assertThat(links().follow(ana, "a", "multiversaltale:moon").error().code())
                .isEqualTo("Station.Already");
        assertThat(saved.getFirst()).isEqualTo(moonLinked());
    }

    @Test
    void aFarBodyMovesWhereTheStationCountsAsBeing() throws Exception {
        start(moonLinked());
        LinkChoice far = links().choices(ana, "a").value().getLast();

        LinkPreview preview = links().preview(ana, "a", far.body()).join().value();
        links().follow(ana, "a", far.body());

        assertThat(preview.hit()).isEmpty();
        assertThat(saved.getFirst().link()).isEqualTo(far.body());
        assertThat(links().choices(ana, "a").value().getFirst().body()).isEqualTo(far.body());
    }

    @Test
    void theCommandListsAsksAndThenDoes() throws Exception {
        start(moonLinked());
        StationModule module = new StationModule(
                stations,
                null,
                null,
                places(),
                null,
                null,
                (player, key) -> key.endsWith("preview") ? key + " {body}" : key,
                turn -> {},
                messenger,
                StationsTest.ghost(false),
                areas,
                hits,
                links(),
                rooms,
                clock);
        StationCommand command = new StationCommand(module, players);

        assertThat(say(command, "follow")).startsWith("none (").contains("moon * (", "earth (");
        assertThat(say(command, "follow Atlantis")).contains("notoffered");
        assertThat(say(command, "follow earth")).contains("follow.preview", "earth");
        assertThat(saved.getFirst()).isEqualTo(moonLinked());
        say(command, "follow earth confirm");
        assertThat(saved.getFirst().link()).isEqualTo(EARTH);
        say(command, "follow none confirm");
        assertThat(saved.getFirst().link()).isEmpty();
    }

    @Test
    void aMicroPlanetIsListedShownAndTypedByItsName() throws Exception {
        start(moonLinked());
        saved.add(new Station(
                        "0f9c",
                        1,
                        "Far Rock",
                        PlayerId.of(java.util.UUID.randomUUID()),
                        Set.of(),
                        Station.State.OPEN,
                        "c",
                        "")
                .withLane("lane", OptionalDouble.of(1.2e8))
                .withMicroPlanet(true));
        StationModule module = new StationModule(
                stations,
                null,
                null,
                places(),
                null,
                null,
                (player, key) -> key.endsWith("preview") ? key + " {body}" : key,
                turn -> {},
                messenger,
                StationsTest.ghost(false),
                areas,
                hits,
                links(),
                rooms,
                clock);
        StationCommand command = new StationCommand(module, players);

        assertThat(say(command, "follow")).contains("Far Rock (Far Rock, ").doesNotContain("0f9c");
        assertThat(say(command, "follow far rock")).contains("follow.preview", "Far Rock");
        say(command, "follow Far Rock confirm");
        assertThat(saved.getFirst().link()).isEqualTo("0f9c");
    }

    @Test
    void theCommandSaysItIsWorkingAndTheAnswerComesToTheChat() throws Exception {
        start(moonLinked());
        List<Runnable> waiting = new ArrayList<>();
        StationLinks links = links();
        links.background = waiting::add;
        StationCommand command = new StationCommand(
                new StationModule(
                        stations,
                        null,
                        null,
                        places(),
                        null,
                        null,
                        (player, key) -> key,
                        turn -> {},
                        messenger,
                        StationsTest.ghost(false),
                        areas,
                        hits,
                        links,
                        rooms,
                        clock),
                players);
        messenger.sent.clear();

        assertThat(say(command, "follow earth")).contains("follow.working");
        assertThat(told()).isEmpty();
        waiting.forEach(Runnable::run);
        assertThat(told()).singleElement().asString().contains("follow.preview");
    }

    private String say(StationCommand command, String line) {
        CommandContext context = new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(new PlayerInfo(ana, "Ana"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of(line);
            }
        };
        return command.execute(context).value().text().orElse("");
    }

    private Places places() {
        return Places.withoutOwners(() -> new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load());
    }

    private double firstCovered() {
        double day = 0;
        while (hits.covering(saved.getFirst()).isEmpty()) {
            day = SkyModel.days(clocks.main) - SkyModel.days(START);
            clocks.main = clocks.main.plus(Duration.ofSeconds(60));
        }
        return day;
    }

    /** The clock at so many days from the start, looked at twice: the first look only finds what is coming. */
    private void at(double days) {
        clocks.main = START.plusNanos((long) (days * Duration.ofDays(1).toNanos()));
        hits.check();
        clocks.main = clocks.main.plusNanos((long) (Duration.ofDays(1).toNanos() * 1.5 / DAY));
        hits.check();
    }

    private List<String> told() {
        return messenger.sent.stream().map(FakeMessenger.Sent::text).toList();
    }
}
