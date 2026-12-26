package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SpaceAreasTest {

    @TempDir
    Path folder;

    private String world = "default";
    private double x;
    private String openSpace;
    private double z;
    private String marsWorld;
    private OpenSpace space;
    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final PlayerId ana = PlayerId.of(UUID.randomUUID());

    private static final SkyRules TURNING = new SkyRules(Month.REAL, false, OptionalInt.empty(), EclipseRate.REAL);
    private static final Function<Spot, Optional<String>> NO_STATION = spot -> Optional.empty();

    @Test
    void aNewStationGoesWithTheBodyItsOwnerIsOn() throws Exception {
        SpaceAreas areas = areas();

        // Before the areas are built there is only the Moon to go with.
        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:moon");
        areas.build(Optional.of(TURNING));

        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:earth");
        world = marsWorld;
        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:mars");
    }

    @Test
    void inOpenSpaceTheStationGoesWithTheNearestBody() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        double day = SkyModel.days(clocks.main);
        world = openSpace;

        // Deep space is not turned: a block there is the logical spot, from the middle of deep space.
        Vec mars = space.at("multiversaltale:mars", day).orElseThrow();
        x = 680_000 + mars.x() + 3_000;
        z = mars.z();
        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:mars");

        x = 680_000 + 5_000;
        z = 0;
        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:sun");

        // Past halfway to Mercury, yet nearer the Sun's surface: the Sun is that wide.
        Vec mercury = space.at("multiversaltale:mercury", day).orElseThrow();
        Vec between = mercury.times(0.5 + 1_000 / mercury.length());
        x = 680_000 + between.x();
        z = between.z();
        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:sun");

        // Inside the Earth's area but by the Moon, which is found only with the area's turn undone.
        Vec moon = space.at("multiversaltale:moon", day).orElseThrow();
        Vec near = space.frame("multiversaltale:earth", day).local(moon);
        x = -10_000 + near.x();
        z = near.z();
        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:moon");
    }

    @Test
    void withTheSkyLeftToHytaleItGoesWithTheBodyOfTheArea() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.empty());

        world = openSpace;
        x = -10_000 + 4_800;
        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:earth");
        x = 680_000 + 5_000;
        assertThat(areas.linkFor(ana, NO_STATION)).isEqualTo("multiversaltale:moon");
    }

    @Test
    void aPlanetWithoutAnAreaIsNotOneToGoWith() throws Exception {
        areas();

        OpenSpace noMars = space.within(body -> body.equals("multiversaltale:mars") ? 0 : 100_000);

        assertThat(noMars.linkable("multiversaltale:mars")).isFalse();
        assertThat(noMars.linkable("multiversaltale:phobos")).isTrue();
    }

    @Test
    void peopleArriveBesideTheBodyTheyComeFrom() throws Exception {
        SpaceAreas areas = areas();
        assertThat(areas.arrival("default")).isEmpty();
        areas.build(Optional.of(TURNING));

        // Where each area stands, then eight radii and 128 out from its body.
        assertThat(areas.arrival("default").orElseThrow().x()).isCloseTo(-10_000 + 1_400, within(1.0));
        assertThat(areas.arrival(marsWorld).orElseThrow())
                .isNotEqualTo(areas.arrival("default").orElseThrow());
        assertThat(areas.arrival(marsWorld).orElseThrow().world()).isEqualTo(openSpace);
        String moonWorld = "multiversaltale_moon";
        // The Moon's area stands at the middle of the world: 640 blocks out, as before there were areas.
        assertThat(areas.arrival(moonWorld).orElseThrow().x()).isCloseTo(640, within(1.0));
    }

    @Test
    void flyingOutOfAnAreaMovesToTheSameLogicalSpotInTheNext() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        double day = SkyModel.days(clocks.main);
        assertThat(areas.step(ana, new Spot(openSpace, 890, 0, 0), 0.05)).isEmpty();

        SpaceAreas.Step step =
                areas.step(ana, new Spot(openSpace, 898, 0, 0), 0.05).orElseThrow();

        Vec logical = space.frame("multiversaltale:moon", day).logical(new Vec(898, 0, 0));
        OpenSpace.Frame earth = space.frame("multiversaltale:earth", day);
        Vec local = earth.local(logical);
        assertThat(step.to().x()).isCloseTo(-10_000 + local.x(), within(1.0));
        assertThat(step.to().z()).isCloseTo(local.z(), within(1.0));
        assertThat(step.turn())
                .isCloseTo(space.frame("multiversaltale:moon", day).turn() - earth.turn(), within(1e-9));
        assertThat(step.stand()).isFalse();
        assertThat(step.kind()).isEqualTo(SpaceAreas.Step.Kind.MOVE);
        // Seen there, the turn is theirs, once.
        SpaceAreas.Step there = areas.step(ana, step.to(), 0.05).orElseThrow();
        assertThat(there).isEqualTo(step.as(SpaceAreas.Step.Kind.ARRIVED));
        // And there they stay: the edge does not throw them back.
        assertThat(areas.step(ana, step.to(), 0.05)).isEmpty();
    }

    @Test
    void aMoveThatDoesNotHappenIsAskedForOnceAndThenOnlyTold() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        Spot out = new Spot(openSpace, 898, 0, 0);
        assertThat(areas.step(ana, out, 1)).isPresent();

        assertThat(areas.step(ana, out, 1)).isEmpty();
        assertThat(areas.step(ana, out, 1).orElseThrow().kind()).isEqualTo(SpaceAreas.Step.Kind.FAILED);
        assertThat(areas.step(ana, out, 10)).isEmpty();

        // After leaving, the next crossing is a new one.
        areas.forget(ana);
        assertThat(areas.step(ana, out, 1).orElseThrow().kind()).isEqualTo(SpaceAreas.Step.Kind.MOVE);
    }

    @Test
    void nobodyIsMovedFromTheStationsOrAnotherWorldOrUnderHytalesSky() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        assertThat(areas.step(ana, new Spot(openSpace, 2_048, 64, 0), 1)).isEmpty();
        assertThat(areas.step(ana, new Spot(marsWorld, 898, 0, 0), 1)).isEmpty();

        areas.build(Optional.empty());
        assertThat(areas.step(ana, new Spot(openSpace, 898, 0, 0), 1)).isEmpty();
    }

    @Test
    void somebodySavedWhereNoAreaIsAnyMoreIsStoodBesideTheMoon() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        SpaceAreas.Step step =
                areas.step(ana, new Spot(openSpace, -900_000, 0, 0), 1).orElseThrow();

        assertThat(step.stand()).isTrue();
        assertThat(step.to().x()).isCloseTo(640, within(1.0));
    }

    private SpaceAreas areas() throws Exception {
        PlaceCatalog catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        Places places = Places.withoutOwners(() -> catalog);
        openSpace = places.get("multiversaltale:open_space").orElseThrow().worldName();
        marsWorld = places.get("multiversaltale:mars").orElseThrow().worldName();
        clocks.main = LocalDateTime.of(2030, 3, 1, 12, 0);
        space = OpenSpace.of(
                places.bodies(), places.all().stream().map(PlaceSheet::id).collect(Collectors.toSet()), TURNING);
        return new SpaceAreas(
                places,
                new NoMovers() {
                    @Override
                    public Optional<Spot> feet(PlayerId player) {
                        return Optional.of(new Spot(world, x, 0, z));
                    }
                },
                new OneWorldLayouts(folder, new RecordingLog()),
                clocks);
    }
}
