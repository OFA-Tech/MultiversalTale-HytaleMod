package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.api.Assertions.withinPercentage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Starlight;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonStationStore;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import net.ofatech.sciencecore.domain.science.Unit;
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

    @Test
    void somebodyWhoComesBackInsideABodyInDeepSpaceIsStoodBesideIt() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        SpaceLayout layout = new OneWorldLayouts(folder, new RecordingLog()).lay(openSpace, space);
        Vec mars = space.at("multiversaltale:mars", SkyModel.days(clocks.main)).orElseThrow();
        Vec at = layout.block(OpenSpace.DEEP, mars).orElseThrow().at();
        Spot inside = new Spot(openSpace, at.x(), at.y(), at.z());

        SpaceAreas.Step step = areas.step(ana, inside, 1).orElseThrow();

        assertThat(step.stand()).isTrue();
        assertThat(layout.local(new SpaceLayout.Block(
                                openSpace, new Vec(step.to().x(), 0, step.to().z())))
                        .orElseThrow()
                        .area())
                .isEqualTo("multiversaltale:mars");

        // Only on coming back: whoever flies into it later just crosses the edge.
        areas.forget(ana);
        areas.step(ana, new Spot(openSpace, 2_048, 64, 0), 1);
        assertThat(areas.step(ana, inside, 1).orElseThrow().stand()).isFalse();
    }

    @Test
    void sunlightIsThatOfTheRealDistanceTheBlocksStandFor() throws Exception {
        areas();

        assertThat(space.sunlight(OpenSpace.DEEP, new Vec(75_000, 0, 0), 0)).isCloseTo(1361, within(0.01));
        assertThat(space.sunlight(OpenSpace.DEEP, new Vec(0, 0, -44_600), 0)).isCloseTo(9_000, within(20.0));
        assertThat(space.sunlight(OpenSpace.DEEP, Vec.ZERO, 0)).isFinite();
    }

    @Test
    void aBlockByAPlanetStandsForItsRealPlace() throws Exception {
        areas();
        String earth = "multiversaltale:earth";
        Vec middle = space.at(earth, 0).orElseThrow();
        Vec real = space.km(earth, middle, 0).orElseThrow();
        double surface = space.radius(earth);
        double moon =
                space.at("multiversaltale:moon", 0).orElseThrow().minus(middle).length();

        assertThat(kmOut(earth, surface)).isCloseTo(6_371, within(30.0));
        assertThat(kmOut(earth, moon)).isCloseTo(384_400, within(1.0));
        double before = 0;
        for (int blocks = 50; blocks < 7_000; blocks += 50) {
            assertThat(kmOut(earth, blocks)).isGreaterThan(before);
            before = kmOut(earth, blocks);
        }
        Vec byMoon = space.at("multiversaltale:moon", 0).orElseThrow().plus(new Vec(0, 0, 64));
        assertThat(space.km("multiversaltale:moon", byMoon, 0)
                        .orElseThrow()
                        .minus(space.km("multiversaltale:moon", byMoon.plus(new Vec(0, 0, -64)), 0)
                                .orElseThrow())
                        .length())
                .isCloseTo(1_737, within(2.0));
        assertThat(space.km(OpenSpace.DEEP, new Vec(75_000, 0, 0), 0)
                        .orElseThrow()
                        .x())
                .isCloseTo(149_597_870.7, within(1.0));
        assertThat(real).isNotNull();
    }

    private double kmOut(String planet, double blocks) {
        Vec middle = space.at(planet, 0).orElseThrow();
        return space.km(planet, middle.plus(new Vec(0, 0, blocks)), 0)
                .orElseThrow()
                .minus(space.km(planet, middle, 0).orElseThrow())
                .length();
    }

    @Test
    void theBodyOfAnAreaShadesTheSideAwayFromTheSun() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        SpaceAreas.Light middle = areas.light(new Spot(openSpace, 0, 0, 0)).orElseThrow();
        Vec sun = middle.toSun();

        SpaceAreas.Light behind = areas.light(new Spot(openSpace, -200 * sun.x(), 0, -200 * sun.z()))
                .orElseThrow();
        SpaceAreas.Light before = areas.light(new Spot(openSpace, 200 * sun.x(), 0, 200 * sun.z()))
                .orElseThrow();

        assertThat(sun.length()).isCloseTo(1, within(1e-9));
        assertThat(behind.shaded()).isTrue();
        assertThat(before.shaded()).isFalse();
        assertThat(before.sunlight()).isBetween(900.0, 1_900.0);
    }

    @Test
    void aStationsDeckHasTheSunOfWhereTheStationIs() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        Spot deck = new Spot(openSpace, StationGrid.x(0), 64, StationGrid.z(0));
        assertThat(areas.light(deck)).isEmpty();

        areas.stationsAt(feet -> Optional.of(station("multiversaltale:mercury", Optional.empty())));
        assertThat(areas.light(deck).orElseThrow().sunlight()).isGreaterThan(5_000);
        assertThat(areas.real(deck).orElseThrow().body()).isEqualTo("multiversaltale:mercury");

        areas.stationsAt(feet -> Optional.of(station("", Optional.of(new Vec(0, 0, 150_000)))));
        SpaceAreas.Light still = areas.light(deck).orElseThrow();
        assertThat(still.sunlight()).isCloseTo(1361 / Math.pow(2, 2 / 0.55), within(0.1));
        assertThat(still.toSun().z()).isCloseTo(-1, within(1e-9));
        assertThat(still.shaded()).isFalse();
        assertThat(areas.real(deck).orElseThrow().body()).isEqualTo(OpenSpace.DEEP);
    }

    @Test
    void aMicroPlanetDeckIsInItsLaneAndMovesWithTheClock() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        OpenSpace space = areas.space().orElseThrow();
        List<OpenSpace.Lane> lanes = space.lanes();
        assertThat(lanes).isNotEmpty();
        OpenSpace.Lane lane = lanes.get(0);
        Spot deck = new Spot(openSpace, StationGrid.x(0), 64, StationGrid.z(0));
        Station micro = new Station(
                "m",
                0,
                "Micro",
                PlayerId.of(UUID.randomUUID()),
                Set.of(),
                Station.State.OPEN,
                "c",
                "",
                Optional.empty(),
                true,
                Optional.of(lane.id()));
        areas.stationsAt(feet -> Optional.of(micro));

        double au = lane.distanceKm() / Unit.ASTRONOMICAL_UNIT.to(Unit.KILOMETRE, 1);
        double periodDays = Positions.YEAR * Math.pow(au, 1.5);
        SpaceAreas.Real first = areas.real(deck).orElseThrow();
        assertThat(first.body()).isEqualTo(Positions.SUN);
        clocks.main = clocks.main.plusSeconds((long) (periodDays / 4 * 86_400));
        SpaceAreas.Real later = areas.real(deck).orElseThrow();
        assertThat(later.body()).isEqualTo(Positions.SUN);
        assertThat(later.km().minus(first.km()).length()).isGreaterThan(1.0); // it moves in its lane
    }

    @Test
    void aDeckThatGoesWithABodyIsAsFarFromItAsItsBlocksSay() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        Spot deck = new Spot(openSpace, StationGrid.x(0), 64, StationGrid.z(0));

        assertThat(deckKm(areas, deck, "multiversaltale:moon", "multiversaltale:moon"))
                .isBetween(1_800.0, 6_000.0);
        assertThat(deckKm(areas, deck, "multiversaltale:earth", "multiversaltale:earth"))
                .isBetween(6_400.0, 20_000.0);
        // No area of its own, so on its planet's scale.
        assertThat(deckKm(areas, deck, "multiversaltale:ganymede", "multiversaltale:ganymede"))
                .isLessThan(100_000);
    }

    /** From the deck of a station with this link to the middle of a body. */
    private double deckKm(SpaceAreas areas, Spot deck, String link, String body) {
        areas.stationsAt(feet -> Optional.of(station(link, Optional.empty())));
        double day = SkyModel.days(clocks.main);
        Vec middle = space.km(
                        OpenSpace.DEEP.equals(body) ? body : area(body),
                        space.at(body, day).orElseThrow(),
                        day)
                .orElseThrow();
        return areas.real(deck).orElseThrow().km().minus(middle).length();
    }

    private String area(String body) {
        return space.areas().contains(body) ? body : "multiversaltale:jupiter";
    }

    private static Station station(String link, Optional<Vec> still) {
        return new Station(
                "a",
                0,
                "Home",
                PlayerId.of(UUID.randomUUID()),
                Set.of(),
                Station.State.OPEN,
                "c",
                link,
                still,
                false,
                Optional.empty());
    }

    @Test
    void thoseInOtherBlocksAreMarkedWhereTheyReallyAre() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        Spot viewer = new Spot(openSpace, 640, 0, 0);
        Vec earth = new OneWorldLayouts(folder, new RecordingLog())
                .lay(openSpace, areas.space().orElseThrow())
                .block("multiversaltale:earth", new Vec(700, 0, 0))
                .orElseThrow()
                .at();
        PlayerId near = PlayerId.of(UUID.randomUUID());
        PlayerId far = PlayerId.of(UUID.randomUUID());
        Map<PlayerId, Spot> others =
                Map.of(near, new Spot(openSpace, 700, 0, 0), far, new Spot(openSpace, earth.x(), earth.y(), earth.z()));

        Map<PlayerId, Spot> marked = areas.elsewhere(viewer, others);

        assertThat(marked).containsOnlyKeys(far);
        double day = SkyModel.days(clocks.main);
        Vec apart = space.frame("multiversaltale:earth", day)
                .logical(new Vec(700, 0, 0))
                .minus(space.frame("multiversaltale:moon", day).logical(new Vec(640, 0, 0)));
        Spot mark = marked.get(far);
        assertThat(Math.hypot(mark.x() - viewer.x(), mark.z() - viewer.z())).isCloseTo(apart.length(), within(1e-6));
        assertThat(areas.elsewhere(new Spot(marsWorld, 0, 0, 0), others)).isEmpty();
    }

    @Test
    void decksOfTwoStationsAreOtherBlocksAndOneDeckIsNot() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        Station first = station("", Optional.of(new Vec(0, 0, 150_000)));
        Station second = new Station(
                "b",
                1,
                "Away",
                PlayerId.of(UUID.randomUUID()),
                Set.of(),
                Station.State.OPEN,
                "c",
                "",
                Optional.of(new Vec(500, 0, 150_000)),
                false,
                Optional.empty());
        areas.stationsAt(feet -> Optional.of(Math.abs(feet.x() - StationGrid.x(0)) < 100 ? first : second));
        Spot viewer = new Spot(openSpace, StationGrid.x(0), 64, StationGrid.z(0));
        PlayerId mate = PlayerId.of(UUID.randomUUID());
        PlayerId neighbour = PlayerId.of(UUID.randomUUID());

        Map<PlayerId, Spot> marked = areas.elsewhere(
                viewer,
                Map.of(
                        mate, new Spot(openSpace, viewer.x() + 2, 64, viewer.z()),
                        neighbour, new Spot(openSpace, StationGrid.x(1), 64, StationGrid.z(1))));

        assertThat(marked).containsOnlyKeys(neighbour);
        assertThat(marked.get(neighbour).x() - viewer.x()).isCloseTo(500, within(1e-6));
    }

    @Test
    void thePlanetsMoonsAndOurSunAreSeen() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        var seen = areas.view(new Spot(openSpace, 640, 0, 0));

        assertThat(seen)
                .extracting(OpenSpace.Seen::body)
                .contains("multiversaltale:moon", "multiversaltale:earth", "multiversaltale:sun")
                .doesNotContain("multiversaltale:open_space");
        // By the Moon, which is near enough to be drawn where and as big as it is.
        OpenSpace.Seen moon = seen.stream()
                .filter(body -> body.body().equals("multiversaltale:moon"))
                .findFirst()
                .orElseThrow();
        assertThat(moon.offset().length()).isCloseTo(150, within(1e-6));
        assertThat(moon.radius() / moon.offset().length()).isCloseTo(64.0 / 640, within(1e-4));
        OpenSpace.Seen earth = seen.stream()
                .filter(body -> body.body().equals("multiversaltale:earth"))
                .findFirst()
                .orElseThrow();
        assertThat(earth.tilt()).isEqualTo(23.44);
        // Drawn where its light comes from, the logical middle, and as big as it looks from the Moon.
        OpenSpace.Seen sun = one(seen, "multiversaltale:sun");
        assertThat(sun.tint()).isEqualTo("Cream");
        assertThat(earth.tint()).isEmpty();
        Vec light = areas.light(new Spot(openSpace, 640, 0, 0)).orElseThrow().toSun();
        assertThat(sun.offset().times(1 / sun.offset().length()).minus(light).length())
                .isLessThan(1e-6);
        assertThat(Math.toDegrees(2 * Math.asin(sun.radius() / sun.offset().length())))
                .isBetween(6.0, 7.0);
        // The farther ones are drawn about the reach and as small as they look from here.
        assertThat(seen).allSatisfy(body -> assertThat(body.offset().length()).isBetween(0.0, 200.0));
    }

    @Test
    void aMoonInFrontOfItsPlanetIsDrawnInFrontOfIt() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        // Arrival at the Moon: the Earth is straight behind it.
        var seen = areas.view(new Spot(openSpace, 640, 0, 0));
        OpenSpace.Seen moon = one(seen, "multiversaltale:moon");
        OpenSpace.Seen earth = one(seen, "multiversaltale:earth");

        assertThat(earth.offset().length() - earth.radius())
                .isGreaterThanOrEqualTo(moon.offset().length() + moon.radius() - 1e-6);
        assertThat(earth.radius() / earth.offset().length()).isCloseTo(159.0 / 5_440, within(1e-3));
    }

    @Test
    void movingPastAMoonNeverMakesThePlanetBehindItJump() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        double before = one(areas.view(new Spot(openSpace, 640, 0, 0)), "multiversaltale:earth")
                .offset()
                .length();
        for (int z = 2; z <= 600; z += 2) {
            double now = one(areas.view(new Spot(openSpace, 640, 0, z)), "multiversaltale:earth")
                    .offset()
                    .length();
            assertThat(now).isCloseTo(before, within(2.0));
            before = now;
        }
        assertThat(before).isCloseTo(150, within(1e-6));
    }

    private static OpenSpace.Seen one(List<OpenSpace.Seen> seen, String body) {
        return seen.stream()
                .filter(found -> found.body().equals(body))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void aBodyWithinReachIsDrawnWhereItIs() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        OpenSpace.Seen moon = areas.view(new Spot(openSpace, 100, 0, 0)).stream()
                .filter(body -> body.body().equals("multiversaltale:moon"))
                .findFirst()
                .orElseThrow();

        assertThat(moon.offset().x()).isCloseTo(-100, within(1e-6));
        assertThat(moon.offset().z()).isCloseTo(0, within(1e-6));
        assertThat(moon.radius()).isCloseTo(64, within(0.1));
    }

    @Test
    void thereIsNothingToSeeOutsideOpenSpace() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        assertThat(areas.view(new Spot(marsWorld, 0, 0, 0))).isEmpty();
    }

    @Test
    void theBodyInTheMiddleOfAnAreaIsOneToLandOn() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        assertThat(areas.bodies(new Spot(openSpace, 0, 0, 0)).orElseThrow())
                .extracting(Body::place)
                .containsExactly("multiversaltale:moon");
        assertThat(areas.bodies(new Spot(openSpace, -10_000 + 1_400, 0, 0)).orElseThrow())
                .singleElement()
                .satisfies(earth -> {
                    assertThat(earth.place()).isEqualTo("multiversaltale:earth");
                    assertThat(earth.position().x()).isCloseTo(-10_000, within(1e-6));
                    assertThat(earth.radius()).isCloseTo(159, within(1.0));
                });
        // Nobody lands on a giant, and there is nothing out in deep space.
        SpaceLayout.Block jupiter = new OneWorldLayouts(folder, new RecordingLog())
                .lay(openSpace, areas.space().orElseThrow())
                .block("multiversaltale:jupiter", Vec.ZERO)
                .orElseThrow();
        assertThat(areas.bodies(new Spot(
                                openSpace, jupiter.at().x(), 0, jupiter.at().z()))
                        .orElseThrow())
                .isEmpty();
        assertThat(areas.bodies(new Spot(openSpace, 680_000 + 5_000, 0, 0)).orElseThrow())
                .isEmpty();
        assertThat(areas.bodies(new Spot(marsWorld, 0, 0, 0))).isEmpty();
    }

    @Test
    void thereIsNoLightByPositionWhileTheSkyIsHytales() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.empty());

        assertThat(areas.light(new Spot(openSpace, 0, 0, 0))).isEmpty();
    }

    private final List<String> fromMods = new ArrayList<>();
    private final RecordingLog log = new RecordingLog();

    private static String star(String id, String watts, boolean orbit) {
        String path = """
                , "orbit": { "around": "multiversaltale:sun",
                  "distance": { "value": 2.0e8, "unit": "km", "rule": "test" },
                  "period": { "value": 900, "unit": "earth days", "rule": "test" } }
                """;
        return """
                { "id": "%s", "name": "test.star", "place": false,
                  "radius": { "value": 695700, "unit": "km", "rule": "test" },
                  "luminosity": %s %s }
                """.formatted(id, watts, orbit ? path : "");
    }

    private static final String TWIN = "{ \"value\": 3.828e26, \"unit\": \"W\", \"rule\": \"test\" }";

    @Test
    void theLightOfTwoStarsAddsUpEachByItsOwnDistance() throws Exception {
        fromMods.add(star("test:star", TWIN, true));
        areas();

        Vec spot = new Vec(0, 0, -100_000);
        List<OpenSpace.Shine> shines = space.shines(OpenSpace.DEEP, spot, 0);

        assertThat(shines).extracting(OpenSpace.Shine::star).containsExactly("multiversaltale:sun", "test:star");
        double au = space.kmTo(OpenSpace.DEEP, spot, "test:star", 0).orElseThrow() / 149_597_870.7;
        assertThat(shines.get(1).light()).isCloseTo(1361 / (au * au), within(1e-6));
        assertThat(space.sunlight(OpenSpace.DEEP, spot, 0))
                .isEqualTo(shines.get(0).light() + shines.get(1).light());
        // On top of it, it is as strong as at its surface and no stronger.
        double surface = 695_700 / 149_597_870.7;
        assertThat(space.shines(OpenSpace.DEEP, space.at("test:star", 0).orElseThrow(), 0)
                        .get(1)
                        .light())
                .isCloseTo(1361 / (surface * surface), within(1.0));
    }

    @Test
    void theBodyThatShadesTheSunLeavesTheLightOfAnotherStar() throws Exception {
        fromMods.add(star("test:star", TWIN, true));
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        Vec sun = areas.light(new Spot(openSpace, 0, 0, 0)).orElseThrow().toSun();

        SpaceAreas.Light behind = areas.light(new Spot(openSpace, -200 * sun.x(), 0, -200 * sun.z()))
                .orElseThrow();

        assertThat(behind.rays()).extracting(SpaceAreas.Ray::shaded).containsExactly(true, false);
        assertThat(behind.sunlight())
                .isEqualTo(
                        behind.rays().get(0).sunlight() + behind.rays().get(1).sunlight());
    }

    @Test
    void aStarIsNotInTheWayOfItsOwnLightButIsInTheSuns() throws Exception {
        fromMods.add(star("test:star", TWIN, true));
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        SpaceAreas.Light behind =
                areas.light(areas.outTo("test:star").orElseThrow().to()).orElseThrow();

        // Beside it, on the side away from the Sun: the star hides the Sun and nothing hides the star.
        assertThat(behind.rays()).extracting(SpaceAreas.Ray::shaded).containsExactly(true, false);
    }

    @Test
    void aStarWithoutStrengthOrPathGivesNothingAndIsToldOnce() throws Exception {
        fromMods.add(star("test:dim", "{ \"unknown\": \"nobody measured it\" }", true));
        fromMods.add(star("test:lost", TWIN, false));
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));

        for (int tick = 0; tick < 3; tick++) {
            assertThat(areas.light(new Spot(openSpace, 0, 0, 0)).orElseThrow().rays())
                    .hasSize(1);
        }

        assertThat(log.lines)
                .filteredOn(line -> line.contains("gives no light"))
                .hasSize(2);
    }

    @Test
    void withOnlyOurSunEveryNumberIsAsItWas() throws Exception {
        for (String sheet :
                List.of("", "{ \"radius\": { \"value\": 700000, \"unit\": \"km\", \"rule\": \"admin\" } }")) {
            if (!sheet.isEmpty()) {
                Files.writeString(folder.resolve("sun.json"), sheet);
            }
            areas();
            for (Vec spot : List.of(new Vec(75_000, 0, 0), new Vec(0, 0, -44_600), new Vec(3, 0, 4), Vec.ZERO)) {
                double au = Math.pow(Math.max(1, Math.hypot(spot.x(), spot.z())) / 75_000, 1 / 0.55);
                assertThat(space.shines(OpenSpace.DEEP, spot, 0)).hasSize(1);
                assertThat(space.sunlight(OpenSpace.DEEP, spot, 0))
                        .isCloseTo(1361 / (au * au), withinPercentage(1e-12));
            }
        }
        // A list of bodies in which the Sun says nothing of its strength.
        OpenSpace silent = OpenSpace.of(List.of(), Set.of(), TURNING);
        assertThat(silent.sunlight(OpenSpace.DEEP, new Vec(75_000, 0, 0), 0)).isEqualTo(1361.0);
    }

    @Test
    void aStarAsWideAsTheSunFitsItsRoomAndTheStationBesideItBurns() throws Exception {
        fromMods.add(star("test:star", TWIN, true));
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        OpenSpace built = areas.space().orElseThrow();
        SpaceLayout layout = new OneWorldLayouts(folder, new RecordingLog()).lay(openSpace, built);

        double ball = built.radius("test:star");
        assertThat(ball).isBetween(4_200.0, 4_300.0);
        // It wants 34,400 blocks; an added body has room for 8,000.
        assertThat(built.areaRadius("test:star")).isEqualTo(8_000);
        Vec middle = layout.block("test:star", Vec.ZERO).orElseThrow().at();
        for (String other : built.areas()) {
            if (!other.equals("test:star")) {
                Vec theirs = layout.block(other, Vec.ZERO).orElseThrow().at();
                assertThat(theirs.minus(middle).length())
                        .as(other)
                        .isGreaterThan(layout.room(other) + layout.room("test:star"));
            }
        }
        assertThat(built.arrival("test:star").orElseThrow()).isGreaterThan(ball);

        Vec station = built.stationSpot("test:star", 0).orElseThrow();
        assertThat(station.minus(built.at("test:star", 0).orElseThrow()).length())
                .isEqualTo(ball + OpenSpace.STATION, within(1e-6));
        areas.stationsAt(feet -> Optional.of(station("test:star", Optional.empty())));
        SpaceAreas.Light deck = areas.light(new Spot(openSpace, StationGrid.x(0), 64, StationGrid.z(0)))
                .orElseThrow();
        assertThat(deck.sunlight()).isGreaterThan(1_000 * Starlight.DEFAULT.full());
    }

    @Test
    void aStarWiderThanItsRoomGetsNoAreaSoNobodyArrivesInsideIt() throws Exception {
        fromMods.add(star("test:giant", TWIN, true).replace("695700", "6957000"));
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        OpenSpace built = areas.space().orElseThrow();
        RecordingLog said = new RecordingLog();
        // The layout is given the space without rooms, as when the areas are built.
        new OneWorldLayouts(folder, said).lay(openSpace, space);

        assertThat(built.radius("test:giant")).isGreaterThan(8_000);
        assertThat(built.areas()).doesNotContain("test:giant");
        assertThat(built.arrival("test:giant")).isEmpty();
        assertThat(built.linkable("test:giant")).isFalse();
        assertThat(said.lines).anyMatch(line -> line.contains("test:giant is too wide"));
    }

    @Test
    void aMoonWithNoAreaOfItsOwnIsNotSomewhereToArriveBeside() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        OpenSpace built = areas.space().orElseThrow();
        String moon = built.nearestFirst(Vec.ZERO, 0).stream()
                .filter(body -> !built.isStar(body) && !built.areas().contains(body))
                .findFirst()
                .orElseThrow();
        Vec there = built.at(moon, 0).orElseThrow();

        assertThat(built.nearestFirst(there, 0)).first().isEqualTo(moon);
        assertThat(built.nearestArrivable(there, 0)).isPresent().get().isNotEqualTo(moon);
    }

    /** Two planets far enough apart that the lane between them has this many blocks of room to the inner one. */
    private static final double INNER_KM = 100e6;

    private static final double OUTER_KM = 200e6;

    /** The formulas as they were before ScienceCore did them; nothing may move. */
    @Test
    void lanesAndStarlightAreWhatTheyWereBeforeScienceCore() throws Exception {
        fromMods.add(star("test:star", "{ \"value\": 1.1e27, \"unit\": \"W\", \"rule\": \"test\" }", true));
        areas();
        double au = Unit.ASTRONOMICAL_UNIT.to(Unit.KILOMETRE, 1);
        for (OpenSpace.Lane lane : space.lanes()) {
            for (double day : new double[] {0, 1.5, 365.256, 40_000}) {
                double angle = 2 * Math.PI * day / (Positions.YEAR * Math.pow(lane.distanceKm() / au, 1.5));
                Vec old = new Vec(Math.cos(angle), 0, Math.sin(angle)).times(sunBlocks(lane.distanceKm()));
                Vec now = space.lanePosition(lane.distanceKm(), day).orElseThrow();
                assertThat(now.minus(old).length()).isLessThan(1e-6);
            }
        }
        for (double blocks : new double[] {1, 640, 30_000, 75_000, 400_000}) {
            Vec spot = new Vec(0, 0, -blocks);
            List<OpenSpace.Shine> shines = space.shines(OpenSpace.DEEP, spot, 0);
            double fromSun = Math.pow(blocks / 75_000, 1 / 0.55);
            assertThat(shines.get(0).light()).isCloseTo(1361.0 / (fromSun * fromSun), withinPercentage(1e-9));
            double km = space.kmTo(OpenSpace.DEEP, spot, "test:star", 0).orElseThrow();
            double fromStar = Math.max(km, 695_700) / au;
            assertThat(shines.get(1).light())
                    .isCloseTo(1361.0 * (1.1e27 / 3.828e26) / (fromStar * fromStar), withinPercentage(1e-9));
        }
    }

    private static double sunBlocks(double km) {
        return 75_000 * Math.pow(km / Unit.ASTRONOMICAL_UNIT.to(Unit.KILOMETRE, 1), 0.55);
    }

    private static final double GAP = sunBlocks((INNER_KM + OUTER_KM) / 2) - sunBlocks(INNER_KM);

    private static double moonKm(double blocks) {
        return 384_400 * Math.pow(blocks / 4_800, 2);
    }

    private static double radiusKm(double blocks) {
        return 3_475.0 / 2 * Math.pow(blocks / 64, 1 / 0.7);
    }

    @Test
    void aLaneIsDroppedWhenAMoonWithItsSizeAndTheStationMarginReachesIt() {
        // A moon with no known radius is 8 blocks.
        double edge = GAP - 8 - OpenSpace.STATION;
        assertThat(spaceWithPlanets(moonKm(edge + 1), 0, null).lanes()).isEmpty();
        assertThat(spaceWithPlanets(moonKm(edge - 1), 0, null).lanes()).hasSize(1);
        // An oval moon comes farther out than half its path.
        assertThat(spaceWithPlanets(moonKm(edge - 1), 0.1, null).lanes()).isEmpty();
    }

    @Test
    void aLaneIsDroppedWhenAPlanetWithTheStationMarginReachesIt() {
        double edge = GAP - OpenSpace.STATION;
        assertThat(spaceWithPlanets(null, 0, radiusKm(edge + 1)).lanes()).isEmpty();
        assertThat(spaceWithPlanets(null, 0, radiusKm(edge - 1)).lanes()).hasSize(1);
    }

    @Test
    void theShippedSheetsOfferEightLanesAndNoBodyEverComesNearOne() throws Exception {
        areas();
        List<OpenSpace.Lane> lanes = space.lanes();
        assertThat(lanes)
                .extracting(lane -> lane.id().replace("multiversaltale:", ""))
                .containsExactly(
                        "mercury-venus",
                        "venus-earth",
                        "earth-mars",
                        "mars-ceres",
                        "ceres-jupiter",
                        "jupiter-saturn",
                        "saturn-uranus",
                        "uranus-neptune");
        double venusEarth = lanes.get(1).distanceKm();
        double spare = sunBlocks(149_598_000 * (1 - 0.0167))
                - sunBlocks(venusEarth)
                - (4_800 * Math.sqrt(384_400 * 1.0549 / 384_400)
                        + space.radius("multiversaltale:moon")
                        + OpenSpace.STATION);
        assertThat(spare).isPositive();
        List<String> bodies = new ArrayList<>(space.areas());
        bodies.add("multiversaltale:moon");
        for (OpenSpace.Lane lane : lanes) {
            for (int day = 0; day < 40_000; day += 3) {
                Vec at = space.lanePosition(lane.distanceKm(), day).orElseThrow();
                for (String body : bodies) {
                    Vec other = space.at(body, day).orElseThrow();
                    assertThat(at.minus(other).length())
                            .as("%s near %s on day %d", lane.id(), body, day)
                            .isGreaterThan(space.radius(body) + OpenSpace.STATION);
                }
            }
        }
    }

    @Test
    void theDeckKeepsItsSavedDistanceOverARestartWhateverTheSheetsSay() throws Exception {
        SpaceAreas areas = areas();
        areas.build(Optional.of(TURNING));
        OpenSpace.Lane lane = areas.space().orElseThrow().lanes().get(0);
        double saved = lane.distanceKm() * 1.1;
        Station micro = new Station(
                "m",
                0,
                "Micro",
                PlayerId.of(UUID.randomUUID()),
                Set.of(),
                Station.State.OPEN,
                "c",
                "",
                Optional.empty(),
                true,
                Optional.of(lane.id()),
                OptionalDouble.of(saved),
                0L);
        Spot deck = new Spot(openSpace, StationGrid.x(0), 64, StationGrid.z(0));
        areas.stationsAt(feet -> Optional.of(micro));
        Vec before = areas.real(deck).orElseThrow().km();

        assertThat(before.length())
                .isCloseTo(saved, within(saved * 0.001))
                .isNotCloseTo(lane.distanceKm(), within(saved * 0.01));
        assertThat(new JsonStationStore(folder, new RecordingLog()).save(micro)).isTrue();
        Station reloaded =
                new JsonStationStore(folder, new RecordingLog()).all().getFirst();
        areas.stationsAt(feet -> Optional.of(reloaded));
        assertThat(areas.real(deck).orElseThrow().km()).isEqualTo(before);
    }

    private static OpenSpace spaceWithPlanets(Double moonOrbitKm, double moonOval, Double innerRadiusKm) {
        Orbit inner = new Orbit(Positions.SUN, known(INNER_KM), known(100.0), known(0.0), false);
        Orbit outer = new Orbit(Positions.SUN, known(OUTER_KM), known(200.0), known(0.0), false);
        List<SkyBody> bodies = new ArrayList<>(List.of(
                body(Positions.SUN, Optional.empty(), Optional.empty()),
                body(
                        "test:inner",
                        Optional.of(inner),
                        Optional.ofNullable(innerRadiusKm).map(SpaceAreasTest::known)),
                body("test:outer", Optional.of(outer), Optional.empty())));
        if (moonOrbitKm != null) {
            Orbit moon = new Orbit(
                    "test:inner", known(moonOrbitKm), known(10.0), known(0.0), false, known(moonOval), known(0.0));
            bodies.add(body("test:moon", Optional.of(moon), Optional.empty()));
        }
        return OpenSpace.of(bodies, Set.of(), TURNING);
    }

    private static SkyBody body(String id, Optional<Orbit> orbit, Optional<Fact<Double>> radius) {
        return new SkyBody(
                id,
                id,
                radius.orElse(new Fact.Unknown<>("<>")),
                new Fact.Unknown<>("<>"),
                orbit,
                Optional.empty(),
                Map.of(),
                SkyBody.Surface.UNKNOWN,
                Optional.empty());
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "<>", Optional.empty());
    }

    private SpaceAreas areas() throws Exception {
        PlaceCatalog catalog =
                new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load(fromMods, Set.of(), true);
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
                clocks,
                log);
    }
}
