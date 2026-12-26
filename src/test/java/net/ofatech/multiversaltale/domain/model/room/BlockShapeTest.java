package net.ofatech.multiversaltale.domain.model.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The boxes are the ones in Hytale 0.8.3's own hitbox files. */
class BlockShapeTest {

    private static final Box DOOR = new Box(0, 0, 0.4, 1, 2, 0.6);
    private static final Box DOOR_OPEN_IN = new Box(0, 0, 0.5, 0.1, 2, 1.5);
    private static final BlockShape LOWER_SLAB = BlockShape.of(List.of(new Box(0, 0, 0, 1, 0.5, 1)));
    private static final BlockShape UPPER_SLAB = BlockShape.of(List.of(new Box(0, 0.5, 0, 1, 1, 1)));
    private static final BlockShape WINDOW = BlockShape.of(List.of(new Box(0, 0, 0.4, 1, 1, 0.6)));

    @Test
    void aBlockRuleWinsOverTheShapeAndAWalkThroughBlockHoldsNoAir() {
        BlockShape slab = BlockShape.of(List.of(new Box(0, 0, 0, 1, 0.5, 1)));

        assertThat(Tightness.YES.shape(true, () -> slab)).isSameAs(BlockShape.FULL);
        assertThat(Tightness.NO.shape(false, () -> slab)).isSameAs(BlockShape.EMPTY);
        assertThat(Tightness.BY_SHAPE.shape(true, () -> slab)).isSameAs(BlockShape.EMPTY);
        assertThat(Tightness.BY_SHAPE.shape(false, () -> slab)).isSameAs(slab);
    }

    @ParameterizedTest
    @EnumSource
    void airCrossesEmptyBlocksAndNeverAFullOne(Side side) {
        assertThat(BlockShape.EMPTY.pockets()).isEqualTo(1);
        assertThat(BlockShape.FULL.pockets()).isZero();
        assertThat(BlockShape.EMPTY.reached(0, side, BlockShape.EMPTY)).containsExactly(0);
        assertThat(BlockShape.EMPTY.reached(0, side, BlockShape.FULL)).isEmpty();
    }

    @Test
    void aLowerSlabBesideAnUpperSlabIsClosedAndTwoAlikeAreOpen() {
        assertThat(LOWER_SLAB.reached(0, Side.EAST, UPPER_SLAB)).isEmpty();
        assertThat(UPPER_SLAB.reached(0, Side.WEST, LOWER_SLAB)).isEmpty();
        assertThat(LOWER_SLAB.reached(0, Side.EAST, LOWER_SLAB)).containsExactly(0);
    }

    @Test
    void aSlabClosesOnlyTheSideItLiesOn() {
        assertThat(BlockShape.EMPTY.reached(0, Side.DOWN, LOWER_SLAB)).containsExactly(0);
        assertThat(BlockShape.EMPTY.reached(0, Side.UP, LOWER_SLAB)).isEmpty();
        assertThat(LOWER_SLAB.reached(0, Side.UP, BlockShape.EMPTY)).containsExactly(0);
        assertThat(LOWER_SLAB.reached(0, Side.DOWN, BlockShape.EMPTY)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(names = {"NORTH", "EAST", "UP"})
    void aPaneHasAPocketOnEachFaceAndNoWayBetweenThem(Side front) {
        BlockShape pane = BlockShape.of(List.of(pane(front)));
        List<Integer> inFront = BlockShape.EMPTY.reached(0, front.opposite(), pane);
        List<Integer> behind = BlockShape.EMPTY.reached(0, front, pane);

        assertThat(pane.pockets()).isEqualTo(2);
        assertThat(inFront).hasSize(1);
        assertThat(behind).hasSize(1).doesNotContainAnyElementsOf(inFront);
        assertThat(pane.reached(inFront.getFirst(), front, BlockShape.EMPTY)).containsExactly(0);
        assertThat(pane.reached(inFront.getFirst(), front.opposite(), BlockShape.EMPTY))
                .isEmpty();
    }

    @Test
    void panesInARowOnlyConnectOnTheSameFace() {
        int front = WINDOW.pocketAt(0.5, 0.5, 0.1);
        int back = WINDOW.pocketAt(0.5, 0.5, 0.9);

        assertThat(front).isNotEqualTo(back);
        assertThat(WINDOW.reached(front, Side.EAST, WINDOW)).containsExactly(front);
        assertThat(WINDOW.reached(back, Side.EAST, WINDOW)).containsExactly(back);
    }

    @Test
    void bothBlocksOfAClosedDoorHoldAirAndBothOfAnOpenOneDoNot() {
        for (int height = 0; height < 2; height++) {
            BlockShape closed = BlockShape.of(List.of(DOOR.from(0, height, 0)));
            BlockShape open = BlockShape.of(List.of(DOOR_OPEN_IN.from(0, height, 0)));

            assertThat(closed.pockets()).isEqualTo(2);
            assertThat(open.pockets()).isEqualTo(1);
            assertThat(open.reached(0, Side.NORTH, BlockShape.EMPTY)).containsExactly(0);
            assertThat(open.reached(0, Side.SOUTH, BlockShape.EMPTY)).containsExactly(0);
        }
    }

    @Test
    void theBlockADoorSwingsIntoKeepsOnlyThePartInsideIt() {
        BlockShape next = BlockShape.of(List.of(DOOR_OPEN_IN.from(0, 0, 1)));

        assertThat(next.pocketAt(0.05, 0.5, 0.25)).isEqualTo(BlockShape.SOLID);
        assertThat(next.pocketAt(0.05, 0.5, 0.75)).isZero();
        assertThat(BlockShape.of(List.of(DOOR.from(0, 2, 0))).pockets()).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource
    void aPartOutsideTheBlockClosesNothing(Side side) {
        BlockShape besideAWall =
                BlockShape.of(List.of(new Box(0, 0, 0, 1, 1, 1).from(2 * side.x, 2 * side.y, 2 * side.z)));

        assertThat(besideAWall.pockets()).isEqualTo(1);
        assertThat(besideAWall.reached(0, side.opposite(), BlockShape.EMPTY)).containsExactly(0);
        assertThat(besideAWall.reached(0, side, BlockShape.EMPTY)).containsExactly(0);
    }

    @Test
    void aTrapdoorClosesDownwardsAndOpensAgainstTheWall() {
        BlockShape closed = BlockShape.of(List.of(new Box(0, 0.8, 0, 1, 1, 1)));
        BlockShape open = BlockShape.of(List.of(new Box(0, 0, 0, 1, 1, 0.1)));

        assertThat(BlockShape.EMPTY.reached(0, Side.DOWN, closed)).isEmpty();
        assertThat(BlockShape.EMPTY.reached(0, Side.DOWN, open)).containsExactly(0);
        assertThat(open.reached(0, Side.DOWN, BlockShape.EMPTY)).containsExactly(0);
    }

    @Test
    void stairsLetAirInOverTheStepAndNotThroughTheBack() {
        BlockShape stairs = BlockShape.of(List.of(new Box(0, 0, 0, 1, 0.5, 1), new Box(0, 0.5, 0.5, 1, 1, 1)));

        assertThat(stairs.pockets()).isEqualTo(1);
        assertThat(BlockShape.EMPTY.reached(0, Side.SOUTH, stairs)).containsExactly(0);
        assertThat(BlockShape.EMPTY.reached(0, Side.NORTH, stairs)).isEmpty();
    }

    @Test
    void airGoesAroundAPostButNotThroughPartsThatTouch() {
        Box left = new Box(0, 0, 0.4, 0.5, 1, 0.6);
        Box right = new Box(0.5, 0, 0.4, 1, 1, 0.6);

        assertThat(BlockShape.of(List.of(left)).pockets()).isEqualTo(1);
        assertThat(BlockShape.of(List.of(left, right)).pockets()).isEqualTo(2);
    }

    @Test
    void partsThatOnlyMeetAtAnEdgeOfFreeSpaceDoNotLetAirThrough() {
        Box lowWest = new Box(0, 0, 0, 0.5, 0.5, 1);
        Box highEast = new Box(0.5, 0.5, 0, 1, 1, 1);

        assertThat(BlockShape.of(List.of(lowWest, highEast)).pockets()).isEqualTo(2);
    }

    @Test
    void theTinyErrorsOfATurnedBlockLeaveNoGap() {
        Box turned = new Box(0.4, 1e-7, -1e-7, 0.6, 0.9999999, 0.9999999);

        assertThat(BlockShape.of(List.of(turned)).pockets()).isEqualTo(2);
    }

    @Test
    void aBlockWithMorePocketsThanCanBeNumberedLetsAirThrough() {
        List<Box> cage = new ArrayList<>();
        for (int i = 1; i < 8; i++) {
            double at = i / 8.0;
            cage.add(new Box(at, 0, 0, at + 0.01, 1, 1));
            cage.add(new Box(0, at, 0, 1, at + 0.01, 1));
            cage.add(new Box(0, 0, at, 1, 1, at + 0.01));
        }

        assertThat(BlockShape.of(cage)).isSameAs(BlockShape.EMPTY);
    }

    private static Box pane(Side front) {
        return new Box(
                front.x == 0 ? 0 : 0.4,
                front.y == 0 ? 0 : 0.4,
                front.z == 0 ? 0 : 0.4,
                front.x == 0 ? 1 : 0.6,
                front.y == 0 ? 1 : 0.6,
                front.z == 0 ? 1 : 0.6);
    }
}
