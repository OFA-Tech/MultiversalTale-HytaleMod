package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.ports.game.LooseThings.Thing;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EdgeThingsTest {

    @TempDir
    Path folder;

    private String openSpace;
    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private EdgeThings edge;
    private SpaceAreas areas;
    private OptionalDouble closedFor = OptionalDouble.empty();

    private static final Vec SPEED = new Vec(3, 0, 0);

    @Test
    void anItemCrossesLikeAPlayerWithItsSpeedTurned() throws Exception {
        start();
        Fake item = new Fake(Thing.Kind.ITEM, out());
        SpaceAreas.Step step = areas.crossing(out()).orElseThrow();

        tick(item);

        assertThat(item.done).containsExactly("move");
        assertThat(item.at).isEqualTo(step.to());
        assertThat(item.turn).isEqualTo(step.turn()).isNotZero();
        assertThat(item.speed.length()).isCloseTo(3, org.assertj.core.api.Assertions.within(1e-9));
        assertThat(item.speed).isNotEqualTo(SPEED);
    }

    @Test
    void anItemWaitsAtTheEdgeUntilTheFarSideIsLoaded() throws Exception {
        start();
        Fake item = new Fake(Thing.Kind.ITEM, out());
        item.loaded = false;

        tick(item);
        tick(item);

        assertThat(item.done).containsExactly("hold", "hold");
        assertThat(item.at).isEqualTo(out());
        item.loaded = true;
        tick(item);
        assertThat(item.done).endsWith("move");
        assertThat(item.speed.length()).isCloseTo(3, org.assertj.core.api.Assertions.within(1e-9));
    }

    @Test
    void aWaitingItemGoesOnIfTheEdgeMovesAway() throws Exception {
        start();
        Fake item = new Fake(Thing.Kind.ITEM, out());
        item.loaded = false;
        tick(item);

        item.at = inside();
        tick(item);

        assertThat(item.speed).isEqualTo(SPEED);
    }

    @Test
    void aShotEndsAtTheEdge() throws Exception {
        start();
        Fake shot = new Fake(Thing.Kind.SHOT, inside());
        tick(shot);
        assertThat(shot.done).isEmpty();

        shot.at = out();
        tick(shot);

        assertThat(shot.done).containsExactly("remove");
    }

    @Test
    void aCreatureTurnsBackToWhereItLastWasInside() throws Exception {
        start();
        Fake creature = new Fake(Thing.Kind.CREATURE, inside());
        tick(creature);

        creature.at = out();
        tick(creature);

        assertThat(creature.done).containsExactly("move");
        assertThat(creature.at).isEqualTo(inside());
        assertThat(creature.speed).isEqualTo(Vec.ZERO);
    }

    @Test
    void aCreatureNeverSeenInsideIsLeftAlone() throws Exception {
        start();
        Fake creature = new Fake(Thing.Kind.CREATURE, out());

        tick(creature);
        tick(creature);

        assertThat(creature.done).isEmpty();
    }

    @Test
    void nothingIsDoneWithWhatIsInNoAreaOrAnotherWorld() throws Exception {
        start();
        Fake lost = new Fake(Thing.Kind.ITEM, new Spot(openSpace, -3_000_000, 0, 0));
        Fake elsewhere = new Fake(Thing.Kind.SHOT, new Spot("default", 898, 0, 0));

        tick(lost, elsewhere);

        assertThat(lost.done).isEmpty();
        assertThat(elsewhere.done).isEmpty();
    }

    @Test
    void onlySoManyAreMovedInOneTickAndTheRestWait() throws Exception {
        start();
        List<Fake> items = new ArrayList<>();
        for (int i = 0; i <= EdgeThings.MOVES_PER_TICK; i++) {
            items.add(new Fake(Thing.Kind.ITEM, out()));
        }

        tick(items.toArray(Fake[]::new));

        assertThat(items).filteredOn(item -> item.done.contains("move")).hasSize(EdgeThings.MOVES_PER_TICK);
        assertThat(items.getLast().done).containsExactly("hold");
        tick(items.getLast());
        assertThat(items.getLast().done).endsWith("move");
    }

    @Test
    void anItemInAClosedStationLastsPastItsReopeningAndKeepsATimer() throws Exception {
        start();
        Fake item = new Fake(Thing.Kind.ITEM, inside());
        Fake shot = new Fake(Thing.Kind.SHOT, inside());
        tick(item);
        assertThat(item.done).isEmpty();

        closedFor = OptionalDouble.of(600);
        tick(item, shot);

        assertThat(item.done).containsExactly("last 720.0");
        assertThat(shot.done).isEmpty();
    }

    private Spot inside() {
        return new Spot(openSpace, 890, 0, 0);
    }

    private Spot out() {
        return new Spot(openSpace, 898, 0, 0);
    }

    private void tick(Fake... things) {
        var each = edge.tick(openSpace);
        for (Fake thing : things) {
            each.accept(thing);
        }
    }

    private void start() throws Exception {
        PlaceCatalog catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        Places places = Places.withoutOwners(() -> catalog);
        openSpace = places.get(Stations.OPEN_SPACE).orElseThrow().worldName();
        clocks.main = LocalDateTime.of(1, 3, 20, 12, 0);
        areas = new SpaceAreas(
                places, new NoMovers(), new OneWorldLayouts(folder, new RecordingLog()), clocks, new RecordingLog());
        areas.build(Optional.of(new SkyRules(Month.REAL, false, OptionalInt.empty(), EclipseRate.REAL)));
        edge = new EdgeThings(areas, spot -> closedFor);
    }

    private static final class Fake implements Thing {

        private final UUID id = UUID.randomUUID();
        private final Kind kind;
        private final List<String> done = new ArrayList<>();
        private Spot at;
        private Vec speed = SPEED;
        private double turn;
        private boolean loaded = true;

        private Fake(Kind kind, Spot at) {
            this.kind = kind;
            this.at = at;
        }

        @Override
        public UUID id() {
            return id;
        }

        @Override
        public Kind kind() {
            return kind;
        }

        @Override
        public Spot at() {
            return at;
        }

        @Override
        public Vec speed() {
            return speed;
        }

        @Override
        public boolean loaded(Spot to) {
            return loaded;
        }

        @Override
        public void move(Spot to, double turned, Vec next) {
            done.add("move");
            at = to;
            turn = turned;
            speed = next;
        }

        @Override
        public void hold(Spot here) {
            done.add("hold");
            at = here;
            speed = Vec.ZERO;
        }

        @Override
        public void lastAtLeast(double seconds) {
            done.add("last " + seconds);
        }

        @Override
        public void remove() {
            done.add("remove");
        }
    }
}
