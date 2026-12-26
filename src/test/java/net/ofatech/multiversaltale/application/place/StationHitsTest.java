package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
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
    /** Days from the start at which the Earth is where the station stands. */
    private static final double THERE = 3;

    @Test
    void aStillStationIsWarnedThenClosedThenOpenAgain() throws Exception {
        start(still());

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
    void nothingClosesWhenHitsAreOff() throws Exception {
        start(still());
        hits.use(() -> false);

        at(THERE);

        assertThat(hits.covering(saved.getFirst())).isEmpty();
        assertThat(told()).isEmpty();
    }

    @Test
    void somebodyOnItsDeckIsSentBesideTheBodyAndItsItemsAreKeptUntilItOpens() throws Exception {
        start(still());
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
    void whoJoinsIsToldAboutTheirClosedStation() throws Exception {
        start(still());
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
                "a", 0, "Home", ana(), Set.of(), Station.State.OPEN, "c", "", Optional.of(new Vec(1.5, 0, -2)));
        store.save(station);

        assertThat(new JsonStationStore(folder, new RecordingLog()).all()).containsExactly(station);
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
        return new Station("a", 0, "Home", ana(), Set.of(), Station.State.OPEN, "c", "", Optional.of(spot));
    }

    private void build() throws Exception {
        if (areas != null) {
            return;
        }
        PlaceCatalog catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        Places places = Places.withoutOwners(() -> catalog);
        openSpace = places.get(Stations.OPEN_SPACE).orElseThrow().worldName();
        clocks.main = START;
        areas = new SpaceAreas(places, new NoMovers(), new OneWorldLayouts(folder, new RecordingLog()), clocks);
        areas.build(Optional.of(new SkyRules(Month.REAL, false, OptionalInt.empty(), EclipseRate.REAL)));
    }

    private void start(Station station) throws Exception {
        build();
        saved.add(station);
        Places places =
                Places.withoutOwners(() -> new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load());
        Stations stations = new Stations(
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
                    public OptionalInt takeSpot() {
                        return OptionalInt.empty();
                    }

                    @Override
                    public boolean save(Station changed) {
                        return true;
                    }

                    @Override
                    public boolean remove(String id) {
                        return false;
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
                null,
                places,
                null,
                null,
                new RecordingLog(),
                null,
                areas);
        hits = new StationHits(
                stations,
                areas,
                places,
                clocks,
                players,
                messenger,
                (player, key) -> key.endsWith("name") ? key : key + " {station} {body} {time}");
        hits.background = Runnable::run;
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
