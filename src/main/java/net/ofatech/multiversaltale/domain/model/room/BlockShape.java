package net.ofatech.multiversaltale.domain.model.room;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.TreeSet;
import java.util.function.ToDoubleFunction;

/**
 * Where air can be inside one block. Free space that is connected inside the block is one pocket, so a closed door has
 * two: air in front of it does not reach the back.
 */
public final class BlockShape {

    /** What {@link #pocketAt} answers inside a solid part. */
    public static final int SOLID = -1;

    /** Pocket numbers are kept in 8 bits. */
    private static final int MOST_POCKETS = 256;

    /** Edges are rounded to a thousandth of a block, so the small errors of a turned block leave no gap. */
    private static final int BLOCK = 1000;

    public static final BlockShape EMPTY = of(List.of());
    public static final BlockShape FULL = of(List.of(new Box(0, 0, 0, 1, 1, 1)));

    private static final List<Integer> FIRST = List.of(0);

    private final int[] xs;
    private final int[] ys;
    private final int[] zs;
    /** 0 is not visited yet, 1 is the first pocket. */
    private final int[] pocketOfCell;

    private final int pockets;
    /** The free parts of each face, by pocket and side. */
    private final List<List<List<Opening>>> openings = new ArrayList<>();

    private BlockShape(List<Box> solid) {
        xs = edges(solid, Box::minX, Box::maxX);
        ys = edges(solid, Box::minY, Box::maxY);
        zs = edges(solid, Box::minZ, Box::maxZ);
        pocketOfCell = new int[(xs.length - 1) * (ys.length - 1) * (zs.length - 1)];
        for (Box box : solid) {
            fill(box);
        }
        int found = 0;
        for (int cell = 0; cell < pocketOfCell.length; cell++) {
            if (pocketOfCell[cell] == 0) {
                flood(cell, ++found);
            }
        }
        pockets = found;
    }

    /** Parts outside the block are ignored. A shape with too many pockets to number lets air through. */
    public static BlockShape of(List<Box> solid) {
        BlockShape shape = new BlockShape(solid);
        return shape.pockets > MOST_POCKETS ? EMPTY : shape;
    }

    public int pockets() {
        return pockets;
    }

    /** The pocket at a point inside the block, each from 0 to 1, or {@link #SOLID}. */
    public int pocketAt(double x, double y, double z) {
        int number = pocketOfCell[cell(slot(xs, x), slot(ys, y), slot(zs, z))];
        return number == SOLID ? SOLID : number - 1;
    }

    /** The pockets of the next block on this side that air from this pocket gets into. */
    public List<Integer> reached(int pocket, Side side, BlockShape next) {
        if (next.pockets == 0) {
            return List.of();
        }
        if (this == EMPTY && next == EMPTY) {
            return FIRST;
        }
        List<Integer> reached = new ArrayList<>(1);
        for (int other = 0; other < next.pockets; other++) {
            if (meet(
                    openings.get(pocket).get(side.ordinal()),
                    next.openings.get(other).get(side.opposite().ordinal()))) {
                reached.add(other);
            }
        }
        return reached;
    }

    private static boolean meet(List<Opening> here, List<Opening> there) {
        for (Opening opening : here) {
            for (Opening other : there) {
                if (opening.overlaps(other)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int[] edges(List<Box> solid, ToDoubleFunction<Box> min, ToDoubleFunction<Box> max) {
        TreeSet<Integer> edges = new TreeSet<>(List.of(0, BLOCK));
        for (Box box : solid) {
            edges.add(rounded(min.applyAsDouble(box)));
            edges.add(rounded(max.applyAsDouble(box)));
        }
        return edges.stream().mapToInt(Integer::intValue).toArray();
    }

    private static int rounded(double edge) {
        return (int) Math.round(Math.clamp(edge, 0, 1) * BLOCK);
    }

    private static int slot(int[] edges, double at) {
        int found = Arrays.binarySearch(edges, rounded(at));
        return Math.min(found >= 0 ? found : -found - 2, edges.length - 2);
    }

    private int cell(int x, int y, int z) {
        return (x * (ys.length - 1) + y) * (zs.length - 1) + z;
    }

    private void fill(Box box) {
        for (int x = 0; x < xs.length - 1; x++) {
            for (int y = 0; y < ys.length - 1; y++) {
                for (int z = 0; z < zs.length - 1; z++) {
                    if (within(xs, x, box.minX(), box.maxX())
                            && within(ys, y, box.minY(), box.maxY())
                            && within(zs, z, box.minZ(), box.maxZ())) {
                        pocketOfCell[cell(x, y, z)] = SOLID;
                    }
                }
            }
        }
    }

    private static boolean within(int[] edges, int slot, double min, double max) {
        return edges[slot] >= rounded(min) && edges[slot + 1] <= rounded(max);
    }

    private void flood(int start, int number) {
        List<List<Opening>> faces = new ArrayList<>();
        for (Side side : Side.values()) {
            faces.add(new ArrayList<>());
        }
        Deque<Integer> open = new ArrayDeque<>(List.of(start));
        pocketOfCell[start] = number;
        while (!open.isEmpty()) {
            int cell = open.remove();
            int z = cell % (zs.length - 1);
            int y = cell / (zs.length - 1) % (ys.length - 1);
            int x = cell / (zs.length - 1) / (ys.length - 1);
            for (Side side : Side.values()) {
                int nextX = x + side.x;
                int nextY = y + side.y;
                int nextZ = z + side.z;
                if (nextX < 0
                        || nextY < 0
                        || nextZ < 0
                        || nextX == xs.length - 1
                        || nextY == ys.length - 1
                        || nextZ == zs.length - 1) {
                    faces.get(side.ordinal()).add(opening(side, x, y, z));
                } else if (pocketOfCell[cell(nextX, nextY, nextZ)] == 0) {
                    pocketOfCell[cell(nextX, nextY, nextZ)] = number;
                    open.add(cell(nextX, nextY, nextZ));
                }
            }
        }
        openings.add(faces);
    }

    private Opening opening(Side side, int x, int y, int z) {
        if (side.x != 0) {
            return new Opening(ys[y], ys[y + 1], zs[z], zs[z + 1]);
        }
        return side.y != 0
                ? new Opening(xs[x], xs[x + 1], zs[z], zs[z + 1])
                : new Opening(xs[x], xs[x + 1], ys[y], ys[y + 1]);
    }

    private record Opening(int fromA, int toA, int fromB, int toB) {

        boolean overlaps(Opening other) {
            return fromA < other.toA && other.fromA < toA && fromB < other.toB && other.fromB < toB;
        }
    }
}
