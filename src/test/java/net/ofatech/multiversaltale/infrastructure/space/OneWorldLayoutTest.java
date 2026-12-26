package net.ofatech.multiversaltale.infrastructure.space;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.Hits;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonAreaStore;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OneWorldLayoutTest {

    @TempDir
    java.nio.file.Path folder;

    /** The shipped sheets, so that a change to one of them is checked too. */
    private OpenSpace space(Map<String, Orbit> more, Set<String> moreWorlds) throws Exception {
        PlaceCatalog catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        Map<String, Orbit> orbits = new HashMap<>(more);
        Map<String, Double> radii = new HashMap<>();
        for (SkyBody body : catalog.sky()) {
            body.orbit().ifPresent(orbit -> orbits.put(body.id(), orbit));
            if (body.radius() instanceof Fact.Known<Double> km) {
                radii.put(body.id(), km.value());
            }
        }
        Set<String> worlds = new HashSet<>(moreWorlds);
        catalog.places().stream().map(PlaceSheet::id).forEach(worlds::add);
        SkyModel sky = new SkyModel(
                new SkyRules(Month.TWENTY_NINE, true, OptionalInt.empty(), EclipseRate.REAL), Optional.empty());
        return new OpenSpace(orbits, radii, worlds, new Positions(sky, orbits));
    }

    private OpenSpace shipped() throws Exception {
        return space(Map.of(), Set.of());
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }

    private final RecordingLog log = new RecordingLog();

    private OneWorldLayout layout(OpenSpace space) {
        return new OneWorldLayout("space", space, new JsonAreaStore(folder.resolve("saved"), log), log);
    }

    private static void apart(OpenSpace space, OneWorldLayout layout) {
        List<String> areas = space.areas();
        for (String one : areas) {
            for (String other : areas) {
                if (!one.equals(other)) {
                    Vec between = layout.block(one, Vec.ZERO)
                            .orElseThrow()
                            .at()
                            .minus(layout.block(other, Vec.ZERO).orElseThrow().at());
                    assertThat(between.length())
                            .as(one + " and " + other)
                            .isGreaterThan(layout.room(one) + layout.room(other));
                }
            }
        }
    }

    /** Nobody arrives at, enters or wakes up in a body without an area. */
    private void nobodyGoesTo(OpenSpace space, OneWorldLayout layout, Vec oldPlace) {
        OpenSpace real = space.within(layout::room);

        assertThat(layout.room(ROCK)).isZero();
        assertThat(layout.block(ROCK, Vec.ZERO)).isEmpty();
        assertThat(real.areas()).doesNotContain(ROCK).contains(OpenSpace.HOME);
        assertThat(real.arrival(ROCK)).isEmpty();
        // Arriving from it.
        assertThat(real.arrivalFrom(ROCK).area()).isEqualTo(OpenSpace.HOME);
        assertThat(layout.block(
                        real.arrivalFrom(ROCK).area(), real.arrivalFrom(ROCK).local()))
                .isPresent();
        // Entering it: going where it is in the sky stays outside any area of its own.
        assertThat(real.areaOf(real.at(ROCK, 0).orElseThrow(), 0, OpenSpace.DEEP))
                .isNotEqualTo(ROCK);
        // Logging in where it used to be.
        Optional<SpaceLayout.Local> there = layout.local(new SpaceLayout.Block("space", oldPlace));
        assertThat(there).isEmpty();
        assertThat(real.instead(there.map(SpaceLayout.Local::area))).contains(real.arrivalFrom(OpenSpace.HOME));
    }

    @Test
    void aBodyWhosePlaceCannotBeReadHasNoArea() throws Exception {
        OpenSpace space = withRock(Map.of(), Set.of());
        Vec place = middle(layout(space), ROCK);
        java.nio.file.Files.writeString(folder.resolve("saved/open-space-areas.json"), "{");

        nobodyGoesTo(space, layout(space), place);
    }

    @Test
    void aBodyWhosePlaceCannotBeSavedHasNoArea() throws Exception {
        OpenSpace space = withRock(Map.of(), Set.of());
        Vec place = middle(layout(space), ROCK);
        java.nio.file.Files.delete(folder.resolve("saved/open-space-areas.json"));
        java.nio.file.Files.delete(folder.resolve("saved"));
        java.nio.file.Files.writeString(folder.resolve("saved"), "in the way");

        nobodyGoesTo(space, layout(space), place);
    }

    @Test
    void somebodyWhoseAreaIsThereStays() throws Exception {
        OpenSpace space = shipped();

        assertThat(space.instead(Optional.of("multiversaltale:mars"))).isEmpty();
        assertThat(space.instead(Optional.of(OpenSpace.STATIONS))).isEmpty();
        assertThat(space.instead(Optional.of(OpenSpace.DEEP))).isEmpty();
        assertThat(space.arrivalFrom("multiversaltale:mars").area()).isEqualTo("multiversaltale:mars");
        assertThat(space.instead(Optional.of("test:gone"))).isPresent();
    }

    @Test
    void noTwoAreasOverlapAlsoWithAnAddedMoonAndPlanet() throws Exception {
        OpenSpace space = space(
                Map.of(
                        "test:rock",
                        new Orbit("multiversaltale:sun", known(3e8), known(900), known(0), false),
                        "test:pebble",
                        new Orbit("test:rock", known(200_000), known(9), known(0), false)),
                Set.of("test:rock", "test:pebble"));

        assertThat(space.areas())
                .contains("multiversaltale:moon", "multiversaltale:io", "multiversaltale:titan", "test:pebble")
                .doesNotContain("multiversaltale:ganymede");
        apart(space, layout(space));
    }

    private static final String ROCK = "test:rock";

    /** An added planet, and as many added moons of the given bodies. */
    private OpenSpace withRock(Map<String, Orbit> more, Set<String> moreWorlds) throws Exception {
        Map<String, Orbit> orbits = new HashMap<>(more);
        orbits.put(ROCK, new Orbit("multiversaltale:sun", known(3e8), known(900), known(0), false));
        Set<String> worlds = new HashSet<>(moreWorlds);
        worlds.add(ROCK);
        return space(orbits, worlds);
    }

    private static Orbit going(String around, double km) {
        return new Orbit(around, known(km), known(9), known(0), false);
    }

    private static Vec middle(OneWorldLayout layout, String body) {
        return layout.block(body, Vec.ZERO).orElseThrow().at();
    }

    @Test
    void anAddedBodyKeepsItsPlaceWhateverIsAddedRemovedOrResized() throws Exception {
        OneWorldLayout first = layout(withRock(Map.of(), Set.of()));
        Vec place = middle(first, ROCK);
        double room = first.room(ROCK);

        // Added before it by name.
        OpenSpace two = withRock(Map.of("test:ant", going("multiversaltale:sun", 2e8)), Set.of("test:ant"));
        OneWorldLayout second = layout(two);
        assertThat(middle(second, ROCK)).isEqualTo(place);
        apart(two, second);

        // Gone: its place is still its own.
        OneWorldLayout without =
                layout(space(Map.of("test:elk", going("multiversaltale:sun", 4e8)), Set.of("test:elk")));
        assertThat(without.local(new SpaceLayout.Block("space", place))
                        .orElseThrow()
                        .area())
                .isEqualTo(ROCK);
        assertThat(middle(without, "test:elk").minus(place).length()).isGreaterThan(room + without.room("test:elk"));
        assertThat(middle(layout(withRock(Map.of(), Set.of())), ROCK)).isEqualTo(place);

        // Grown by a moon far out: held to its room, and the admin is told.
        log.lines.clear();
        OpenSpace grown = withRock(Map.of("test:pebble", going(ROCK, 2e6)), Set.of());
        OneWorldLayout third = layout(grown);
        assertThat(middle(third, ROCK)).isEqualTo(place);
        assertThat(third.room(ROCK)).isEqualTo(room);
        assertThat(grown.areaRadius(ROCK)).isGreaterThan(room);
        assertThat(grown.within(third::room).areaRadius(ROCK)).isEqualTo(room);
        // Even where there is hardly room, nobody arrives outside the area.
        assertThat(grown.within(body -> 100).arrival(ROCK).orElseThrow()).isLessThan(100);
        assertThat(log.contains("WARN Open space: the area of " + ROCK)).isTrue();
        // Shrunk again: the room, and so what each block means, stays.
        assertThat(layout(withRock(Map.of(), Set.of())).room(ROCK)).isEqualTo(room);
    }

    @Test
    void aFarMoonOfTheEarthOrAHugeBodyNeverMakesAreasOverlap() throws Exception {
        OpenSpace space = withRock(
                Map.of(
                        "test:far",
                        going("multiversaltale:earth", 5e6),
                        "test:wide",
                        going(ROCK, 1e12),
                        "test:next",
                        going("multiversaltale:sun", 5e8)),
                Set.of("test:far", "test:next"));

        OneWorldLayout layout = layout(space);

        OpenSpace held = space.within(layout::room);
        assertThat(held.areaRadius("multiversaltale:earth")).isEqualTo(7_000);
        assertThat(held.areaRadius(ROCK)).isEqualTo(8_000);
        assertThat(log.contains("WARN Open space: the area of multiversaltale:earth"))
                .isTrue();
        assertThat(log.contains("WARN Open space: the area of " + ROCK)).isTrue();
        apart(held, layout);
        assertThat(middle(layout, "multiversaltale:moon")).isEqualTo(Vec.ZERO);
    }

    @Test
    void anUnreadableFileIsLeftAloneAndAddedBodiesGetNoArea() throws Exception {
        java.nio.file.Path file = folder.resolve("saved/open-space-areas.json");
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.writeString(file, "{ half");
        OpenSpace space = withRock(Map.of(), Set.of());

        OneWorldLayout layout = layout(space);

        assertThat(layout.room(ROCK)).isZero();
        assertThat(layout.room("multiversaltale:moon")).isEqualTo(900);
        OpenSpace held = space.within(layout::room);
        assertThat(held.areaOf(held.at(ROCK, 0).orElseThrow(), 0, OpenSpace.DEEP))
                .isEqualTo(OpenSpace.DEEP);
        assertThat(java.nio.file.Files.readString(file)).isEqualTo("{ half");
        assertThat(log.contains("ERROR The open-space areas")).isTrue();
    }

    @Test
    void theShippedRoomsHoldTheShippedAreasAndNeverTouch() throws Exception {
        OpenSpace space = shipped();
        OneWorldLayout layout = layout(space);
        for (String area : space.areas()) {
            assertThat(layout.room(area)).as(area).isGreaterThanOrEqualTo(space.areaRadius(area));
        }
        String[] all = {
            "moon",
            "io",
            "europa",
            "callisto",
            "titan",
            "earth",
            "mars",
            "venus",
            "ceres",
            "mercury",
            "pluto",
            "neptune",
            "saturn",
            "uranus",
            "jupiter"
        };
        for (String one : all) {
            for (String other : all) {
                String a = "multiversaltale:" + one;
                String b = "multiversaltale:" + other;
                if (!a.equals(b)) {
                    assertThat(middle(layout, a).minus(middle(layout, b)).length())
                            .as(one + " and " + other)
                            .isGreaterThan(layout.room(a) + layout.room(b));
                }
            }
        }
        assertThat(log.lines).isEmpty();
    }

    @Test
    void theStationGridFullTouchesNoAreaAndEnds() throws Exception {
        OpenSpace space = shipped();
        OneWorldLayout layout = layout(space);
        int free = 0;
        int refused = 0;
        for (int spot = 0; spot < 20_000; spot++) {
            double x = StationGrid.x(spot);
            double z = StationGrid.z(spot);
            if (!layout.free(x, z, OpenSpace.STATION)) {
                refused++;
                continue;
            }
            free++;
            for (String area : space.areas()) {
                Vec middle = layout.block(area, Vec.ZERO).orElseThrow().at();
                assertThat(new Vec(x, 0, z).minus(middle).length())
                        .isGreaterThan(space.areaRadius(area) + OpenSpace.STATION);
            }
        }
        assertThat(free).isGreaterThan(3_000);
        assertThat(refused).isPositive();
        assertThat(layout.free(OneWorldLayout.GRID_END - OpenSpace.STATION, 15_000, OpenSpace.STATION))
                .isTrue();
        assertThat(layout.free(OneWorldLayout.GRID_END, 15_000, OpenSpace.STATION))
                .isFalse();
    }

    @Test
    void everyArrivalSpotIsInItsAreaAndClearOfEveryMoonForAWholeOrbit() throws Exception {
        OpenSpace space = shipped();
        for (String area : space.areas()) {
            double out = space.arrival(area).orElseThrow();
            assertThat(out).as(area).isLessThan(space.areaRadius(area));
            assertThat(out).as(area).isGreaterThan(8 * space.radius(area));
            for (double day = 0; day < 400; day += 0.05) {
                Vec spot = space.frame(area, day).logical(new Vec(out, 0, 0));
                for (String body : List.of(
                        "multiversaltale:moon",
                        "multiversaltale:phobos",
                        "multiversaltale:deimos",
                        "multiversaltale:io",
                        "multiversaltale:europa",
                        "multiversaltale:ganymede",
                        "multiversaltale:callisto",
                        "multiversaltale:enceladus",
                        "multiversaltale:titan",
                        "multiversaltale:titania",
                        "multiversaltale:triton")) {
                    if (!body.equals(area)) {
                        assertThat(spot.minus(space.at(body, day).orElseThrow()).length())
                                .as(area + " arrival and " + body + " on day " + day)
                                .isGreaterThan(space.radius(body));
                    }
                }
            }
        }
    }

    @Test
    void arrivalStepsPastAMoonThatWouldBeThere() throws Exception {
        double at = shipped().arrival("multiversaltale:venus").orElseThrow();
        // A moon of Venus whose ring is exactly where one would arrive.
        double km = 384_400 * Math.pow(at / 4_800, 2);
        OpenSpace space = space(
                Map.of("test:pebble", new Orbit("multiversaltale:venus", known(km), known(3), known(0), false)),
                Set.of("test:pebble"));

        assertThat(Math.abs(space.arrival("multiversaltale:venus").orElseThrow() - at))
                .isGreaterThan(space.areaRadius("test:pebble"));
    }

    @Test
    void aPlanetsAreaHoldsEveryOneOfItsMoons() throws Exception {
        OpenSpace space = shipped();
        for (String[] moon : new String[][] {
            {"moon", "earth"},
            {"phobos", "mars"},
            {"deimos", "mars"},
            {"io", "jupiter"},
            {"europa", "jupiter"},
            {"ganymede", "jupiter"},
            {"callisto", "jupiter"},
            {"enceladus", "saturn"},
            {"titan", "saturn"},
            {"titania", "uranus"},
            {"triton", "neptune"}
        }) {
            String id = "multiversaltale:" + moon[0];
            String planet = "multiversaltale:" + moon[1];
            double reach = space.areas().contains(id) ? space.areaRadius(id) : space.radius(id);
            double ring = space.at(id, 0)
                    .orElseThrow()
                    .minus(space.at(planet, 0).orElseThrow())
                    .length();
            assertThat(space.areaRadius(planet)).as(id).isGreaterThan(ring + reach);
        }
    }

    @Test
    void aSpotGoesToItsAreaAndBackToTheSameLogicalSpot() throws Exception {
        OpenSpace space = shipped();
        SpaceLayout layout = layout(space);
        double day = 17.3;
        for (String area : space.areas()) {
            Vec logical = space.at(area, day)
                    .orElseThrow()
                    .plus(new Vec(space.arrival(area).orElseThrow(), 5, 30));

            SpaceLayout.Block block =
                    layout.block(area, space.frame(area, day).local(logical)).orElseThrow();
            SpaceLayout.Local back = layout.local(block).orElseThrow();

            assertThat(back.area()).isEqualTo(area);
            assertThat(space.frame(back.area(), day)
                            .logical(back.at())
                            .minus(logical)
                            .length())
                    .isCloseTo(0, within(1e-6));
        }
        assertThat(layout.local(layout.block(OpenSpace.DEEP, new Vec(-600_000, 0, 9))
                                .orElseThrow())
                        .orElseThrow()
                        .area())
                .isEqualTo(OpenSpace.DEEP);
        assertThat(layout.local(new SpaceLayout.Block("space", new Vec(1_024, 0, 0)))
                        .orElseThrow()
                        .area())
                .isEqualTo(OpenSpace.STATIONS);
    }

    @Test
    void theParentIsAlwaysOnTheSameSideAndAMoonsAreaComesBeforeItsPlanets() throws Exception {
        OpenSpace space = shipped();
        for (double day : new double[] {0, 3.4, 11}) {
            Vec earth = space.frame("multiversaltale:moon", day)
                    .local(space.at("multiversaltale:earth", day).orElseThrow());
            assertThat(earth.x()).isCloseTo(-4_800, within(100.0));
            assertThat(earth.z()).isCloseTo(0, within(1e-6));

            Vec io = space.at("multiversaltale:io", day).orElseThrow();
            assertThat(space.areaOf(io.plus(new Vec(300, 0, 0)), day, OpenSpace.DEEP))
                    .isEqualTo("multiversaltale:io");
        }
    }

    @Test
    void aStillStationIsHitWhenABodyComesAndFreeWhenItHasGone() throws Exception {
        OpenSpace space = shipped();
        // Venus has no moon that could get there first.
        String venus = "multiversaltale:venus";
        Vec station = space.at(venus, 5).orElseThrow();
        double second = 1.0 / 2_880;

        Hits.Hit hit = Hits.next(space, space.canHit(Optional.empty()), day -> station, 0, 30, 10 * second)
                .orElseThrow();

        double reach = space.radius(venus) + OpenSpace.STATION;
        assertThat(hit.body()).isEqualTo(venus);
        assertThat(hit.from()).isLessThan(5);
        assertThat(hit.to()).isGreaterThan(5);
        for (double day : new double[] {hit.from(), hit.to() - 10 * second}) {
            assertThat(space.at(venus, day).orElseThrow().minus(station).length())
                    .isLessThan(reach);
        }
        for (double day : new double[] {hit.from() - 10 * second, hit.to()}) {
            assertThat(space.at(venus, day).orElseThrow().minus(station).length())
                    .isGreaterThanOrEqualTo(reach);
        }
        // Asked in the middle of it, it has already begun.
        assertThat(Hits.next(space, space.canHit(Optional.empty()), day -> station, 5, 30, 10 * second)
                        .orElseThrow()
                        .from())
                .isEqualTo(5);
        assertThat(Hits.next(
                        space, space.canHit(Optional.empty()), day -> station, 0, hit.from() - second, 10 * second))
                .isEmpty();
    }

    @Test
    void aStationThatGoesWithABodyIsHitOnlyByThatBodysMoons() throws Exception {
        OpenSpace space = shipped();
        String moon = "multiversaltale:moon";
        String mars = "multiversaltale:mars";

        assertThat(space.canHit(Optional.of(moon))).isEmpty();
        assertThat(space.canHit(Optional.of(mars))).containsExactly("multiversaltale:deimos", "multiversaltale:phobos");
        assertThat(space.canHit(Optional.empty())).contains("multiversaltale:sun", moon, mars);
        // A station on Phobos's ring is met by it.
        Vec ring =
                space.frame(mars, 0).local(space.at("multiversaltale:phobos", 0).orElseThrow());
        assertThat(Hits.next(
                        space,
                        space.canHit(Optional.of(mars)),
                        day -> space.frame(mars, day).logical(ring),
                        0,
                        1,
                        10.0 / 2_880))
                .isPresent();
    }

    @Test
    void theEdgeIsLeftFartherOutThanItIsEntered() throws Exception {
        OpenSpace space = shipped();
        String venus = "multiversaltale:venus";
        Vec nearEdge = space.at(venus, 0).orElseThrow().plus(new Vec(space.areaRadius(venus) - 4, 0, 0));

        assertThat(space.areaOf(nearEdge, 0, OpenSpace.DEEP)).isEqualTo(OpenSpace.DEEP);
        assertThat(space.areaOf(nearEdge, 0, venus)).isEqualTo(venus);
    }
}
