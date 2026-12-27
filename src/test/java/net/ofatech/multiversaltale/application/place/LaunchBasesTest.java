package net.ofatech.multiversaltale.application.place;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BasePlan;
import net.ofatech.multiversaltale.domain.model.base.BaseResult;
import net.ofatech.multiversaltale.domain.model.base.BaseResult.End;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseSite;
import net.ofatech.multiversaltale.domain.ports.place.LaunchBaseStore;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.NoMovers;
import org.junit.jupiter.api.Test;

class LaunchBasesTest {

    private static final PlayerId ADMIN = PlayerId.of(java.util.UUID.randomUUID());
    private static final String WORLD = "mars";
    /** Standing on ground whose top is at y 63. */
    private static final Cell FEET = new Cell(0, 64, 0);

    private final Site site = new Site();
    private final Claims claims = new Claims();
    private final Store store = new Store();
    private boolean allowed = true;
    private boolean placeHere = true;
    private boolean air;
    private double x;

    private LaunchBases bases() {
        LaunchBases bases = new LaunchBases(site, store, new LaunchBases.Around() {
            @Override
            public boolean allowed(PlayerId player) {
                return allowed;
            }

            @Override
            public Optional<net.ofatech.multiversaltale.domain.model.place.Spot> feet(PlayerId player) {
                return Optional.of(new net.ofatech.multiversaltale.domain.model.place.Spot(
                        WORLD, FEET.x() + 0.5, FEET.y(), FEET.z() + 0.5));
            }

            @Override
            public boolean place(String world) {
                return placeHere;
            }

            @Override
            public boolean needsAir(String world) {
                return air;
            }
        });
        bases.claims(claims);
        return bases;
    }

    private LaunchBases basesWithoutClaims() {
        return new LaunchBases(site, store, new LaunchBases.Around() {
            @Override
            public boolean allowed(PlayerId player) {
                return allowed;
            }

            @Override
            public Optional<net.ofatech.multiversaltale.domain.model.place.Spot> feet(PlayerId player) {
                return Optional.of(new net.ofatech.multiversaltale.domain.model.place.Spot(
                        WORLD, FEET.x() + 0.5, FEET.y(), FEET.z() + 0.5));
            }

            @Override
            public boolean place(String world) {
                return placeHere;
            }

            @Override
            public boolean needsAir(String world) {
                return air;
            }
        });
    }

    private BaseResult place(LaunchBases bases) {
        return bases.place(ADMIN).join();
    }

    private BaseResult remove(LaunchBases bases, boolean confirmed) {
        return bases.remove(ADMIN, confirmed).join();
    }

    @Test
    void placesTheBuildingOnTopOfTheGroundAndClaimsIt() {
        LaunchBases bases = bases();

        assertEquals(End.PLACED, place(bases).end());

        LaunchBase base = store.all().getFirst();
        assertEquals(LaunchBase.State.STANDING, base.state());
        assertEquals(new Cell(0, 64, -9), base.centre());
        assertEquals(BasePlan.PAD, site.blocks.get(new Cell(0, 64, -9)));
        assertEquals(BasePlan.DOOR, site.blocks.get(new Cell(0, 65, -9)));
        assertTrue(!site.blocks.containsValue(BasePlan.AIR_MAKER));
        assertEquals(1, claims.held.size());
    }

    @Test
    void aPlaceWithoutAirGetsAnAirMaker() {
        air = true;

        place(bases());

        assertEquals(BasePlan.AIR_MAKER, site.blocks.get(new Cell(0, 65, -14)));
    }

    @Test
    void refusesWithoutThePermissionOrOutsideOurPlacesOrWhenItCannotRead() {
        allowed = false;
        assertEquals(End.NOT_ALLOWED, place(bases()).end());
        assertEquals(End.NOT_ALLOWED, remove(bases(), true).end());
        allowed = true;
        placeHere = false;
        assertEquals(End.WRONG_WORLD, place(bases()).end());
        placeHere = true;
        store.readable = false;
        assertEquals(End.UNREADABLE, place(bases()).end());
        assertTrue(site.blocks.isEmpty());
        assertTrue(claims.held.isEmpty());
    }

    @Test
    void namesWhatIsInTheWayAndChangesNothing() {
        site.blocks.put(new Cell(3, 66, -9), "Wood_Planks");

        BaseResult result = place(bases());

        assertEquals(new BaseResult(End.IN_THE_WAY, "Wood_Planks"), result);
        assertEquals(1, site.blocks.size());
        assertTrue(claims.held.isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void refusesGroundWithAHoleUnderThePad() {
        site.holes.add(new Cell(7, 63, -16));

        assertEquals(End.NO_GROUND, place(bases()).end());
        assertTrue(site.blocks.isEmpty());
    }

    @Test
    void aClaimThatCannotBeMadeLeavesNothing() {
        claims.full = true;

        assertEquals(End.CLAIM, place(bases()).end());
        assertTrue(site.blocks.isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void placingWithoutClaimsIsRefusedAndLeavesNothing() {
        LaunchBases bases = basesWithoutClaims();

        assertEquals(End.CLAIM, place(bases).end());
        assertTrue(site.blocks.isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void removingStandingWithoutClaimsIsRefusedAndChangesNothing() {
        LaunchBases bases = basesWithoutClaims();
        store.keep(standing("a", 0));
        int blocksBefore = site.blocks.size();
        List<LaunchBase> recordsBefore = new ArrayList<>(store.all());

        assertEquals(End.FAILED, remove(bases, true).end());

        assertEquals(blocksBefore, site.blocks.size());
        assertEquals(recordsBefore, store.all());
    }

    @Test
    void recoverWithoutClaimsLeavesHalfDoneBasesUntilClaimsArrive() {
        LaunchBases bases = basesWithoutClaims();
        store.keep(new LaunchBase(
                "placing", WORLD, new Cell(0, 64, -9), 0, false, LaunchBase.State.PLACING, Optional.of("c1")));
        store.keep(new LaunchBase(
                "removing", WORLD, new Cell(100, 64, 0), 0, false, LaunchBase.State.REMOVING, Optional.of("c2")));
        int blocksBefore = site.blocks.size();

        bases.recover().join();

        assertEquals(blocksBefore, site.blocks.size());
        assertEquals(2, store.all().size());

        bases.claims(claims);
        bases.recover().join();

        assertTrue(store.all().isEmpty());
    }

    @Test
    void aBlockPutThereWhileTheLandWasClaimedIsNotReplaced() {
        claims.meanwhile = () -> site.blocks.put(new Cell(0, 65, -9), "Wood_Planks");

        assertEquals(End.FAILED, place(bases()).end());
        assertEquals(Map.of(new Cell(0, 65, -9), "Wood_Planks"), site.blocks);
        assertTrue(claims.held.isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void aBuildThatFailsHalfwayIsTakenBack() {
        site.failAfter = 40;

        assertEquals(End.FAILED, place(bases()).end());
        assertTrue(site.blocks.isEmpty());
        assertTrue(claims.held.isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void removingAsksFirstAndThenTakesBackOnlyOurBlocks() {
        LaunchBases bases = bases();
        place(bases);
        int built = site.blocks.size();

        assertEquals(End.ASK, remove(bases, false).end());
        assertEquals(built, site.blocks.size());
        assertEquals(End.REMOVED, remove(bases, true).end());
        assertTrue(site.blocks.isEmpty());
        assertTrue(claims.held.isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void theYesOfThePageIsOnlyForTheBaseThatWasAskedAbout() {
        store.keep(standing("a", 0));
        store.keep(standing("b", 100));
        LaunchBaseModule module = new LaunchBaseModule(
                site,
                store,
                null,
                null,
                new NoMovers() {
                    @Override
                    public Optional<Spot> feet(PlayerId player) {
                        return Optional.of(new Spot(WORLD, x, 64, 0));
                    }
                },
                (player, node) -> true,
                (player, key) -> key,
                new FakeMessenger());
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(LaunchBaseClaims.class, claims);
        module.start(new ModuleContext(
                new Capabilities() {
                    @Override
                    public <T> Optional<T> find(Class<T> capability) {
                        return Optional.ofNullable(offered.get(capability)).map(capability::cast);
                    }
                },
                null,
                null,
                null,
                null));

        assertEquals(new BaseResult(End.ASK, "a"), module.remove(ADMIN, false).join());
        assertTrue(module.asked(ADMIN));
        x = 100;
        assertTrue(!module.asked(ADMIN));
        assertEquals(new BaseResult(End.ASK, "b"), module.confirm(ADMIN).join());
        assertEquals(2, store.all().size());
        assertEquals(End.REMOVED, module.confirm(ADMIN).join().end());
        assertEquals(List.of(standing("a", 0)), store.all());
    }

    private static LaunchBase standing(String id, int x) {
        return new LaunchBase(id, WORLD, new Cell(x, 64, 0), 0, false, LaunchBase.State.STANDING, Optional.empty());
    }

    @Test
    void somethingFixedToTheOutsideBlocksTheRemovalToo() {
        LaunchBases bases = bases();
        place(bases);
        // Beside the pad's edge, on the hut's outer wall, and on the roof.
        for (Cell outside : List.of(new Cell(8, 64, -9), new Cell(4, 66, -12), new Cell(0, 69, -12))) {
            site.blocks.put(outside, "Furniture_Crude_Torch");

            assertEquals(new BaseResult(End.CHANGED, "Furniture_Crude_Torch"), remove(bases, true));

            site.blocks.remove(outside);
        }
        assertEquals(End.REMOVED, remove(bases, true).end());
    }

    @Test
    void doesNotRemoveWhileSomethingElseWasPutOnIt() {
        LaunchBases bases = bases();
        place(bases);
        site.blocks.put(new Cell(2, 65, -5), "Furniture_Crude_Chest_Small");
        int blocks = site.blocks.size();

        assertEquals(new BaseResult(End.CHANGED, "Furniture_Crude_Chest_Small"), remove(bases, true));
        assertEquals(blocks, site.blocks.size());
        assertEquals(1, claims.held.size());
        assertEquals(1, store.all().size());
    }

    @Test
    void removingFindsNoBaseFarAway() {
        LaunchBases bases = bases();
        store.keep(new LaunchBase(
                "far", WORLD, new Cell(500, 64, 500), 0, false, LaunchBase.State.STANDING, Optional.empty()));

        assertEquals(End.NO_BASE, remove(bases, true).end());
    }

    @Test
    void aPlacingCutOffByACrashIsCleanedUpButForeignBlocksStay() {
        LaunchBase half = new LaunchBase(
                "half", WORLD, new Cell(0, 64, -9), 0, false, LaunchBase.State.PLACING, Optional.empty());
        store.keep(half);
        claims.held.put("orphan", half.claimName());
        site.blocks.put(new Cell(0, 64, -9), BasePlan.PAD);
        site.blocks.put(new Cell(1, 65, -9), "Wood_Planks");

        bases().recover().join();

        assertEquals(Map.of(new Cell(1, 65, -9), "Wood_Planks"), site.blocks);
        assertTrue(claims.held.isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void aBaseInAWorldThatIsNotOpenIsKeptForLater() {
        store.keep(new LaunchBase(
                "shut", WORLD, new Cell(0, 64, -9), 0, false, LaunchBase.State.REMOVING, Optional.empty()));
        site.open = false;

        bases().recover().join();

        assertEquals(1, store.all().size());
    }

    private static final class Site implements LaunchBaseSite {
        private final Map<Cell, String> blocks = new HashMap<>();
        private final Set<Cell> holes = new HashSet<>();
        private int failAfter = Integer.MAX_VALUE;
        private boolean open = true;

        @Override
        public OptionalInt heading(PlayerId player) {
            return OptionalInt.of(0);
        }

        @Override
        public boolean mainWorld(String world) {
            return false;
        }

        @Override
        public CompletableFuture<Optional<Map<Cell, Block>>> read(String world, Collection<Cell> cells) {
            if (!open) {
                return CompletableFuture.completedFuture(Optional.empty());
            }
            Map<Cell, Block> found = new HashMap<>();
            for (Cell cell : cells) {
                boolean ground = cell.y() == 63 && !holes.contains(cell);
                found.put(cell, new Block(blocks.getOrDefault(cell, ground ? "Soil_Grass" : ""), ground));
            }
            return CompletableFuture.completedFuture(Optional.of(found));
        }

        @Override
        public CompletableFuture<Boolean> build(String world, List<BasePlan.Part> parts, int facing) {
            for (BasePlan.Part part : parts) {
                if (failAfter-- == 0) {
                    return CompletableFuture.completedFuture(false);
                }
                blocks.put(part.part(), part.block());
            }
            return CompletableFuture.completedFuture(true);
        }

        @Override
        public CompletableFuture<Boolean> empty(String world, List<Cell> cells) {
            for (Cell cell : cells) {
                // As the game does: taking a door away takes both of its cells.
                if (BasePlan.DOOR.equals(blocks.remove(cell))) {
                    blocks.remove(new Cell(cell.x(), cell.y() + 1, cell.z()), BasePlan.DOOR);
                }
            }
            return CompletableFuture.completedFuture(true);
        }
    }

    private static final class Claims implements LaunchBaseClaims {
        private final Map<String, String> held = new HashMap<>();
        private boolean full;
        private int made;
        private Runnable meanwhile = () -> {};

        @Override
        public Optional<String> create(String name, String world, Collection<Cell> cells) {
            if (full) {
                return Optional.empty();
            }
            String id = "claim-" + ++made;
            held.put(id, name);
            meanwhile.run();
            return Optional.of(id);
        }

        @Override
        public Optional<String> find(String name, String world) {
            return held.entrySet().stream()
                    .filter(entry -> entry.getValue().equals(name))
                    .map(Map.Entry::getKey)
                    .findFirst();
        }

        @Override
        public boolean release(String claimId) {
            held.remove(claimId);
            return true;
        }
    }

    private static final class Store implements LaunchBaseStore {
        private final Map<String, LaunchBase> saved = new LinkedHashMap<>();
        private boolean readable = true;

        @Override
        public boolean readable() {
            return readable;
        }

        @Override
        public List<LaunchBase> all() {
            return new ArrayList<>(saved.values());
        }

        @Override
        public boolean keep(LaunchBase base) {
            saved.put(base.id(), base);
            return true;
        }

        @Override
        public boolean forget(String id) {
            saved.remove(id);
            return true;
        }
    }
}
