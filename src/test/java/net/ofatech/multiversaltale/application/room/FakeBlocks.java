package net.ofatech.multiversaltale.application.room;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;

/** An empty world to build rooms in. */
public final class FakeBlocks implements AirBlocks {

    private static final int TOP = 319;

    final Set<Area> notLoaded = new HashSet<>();
    public int shapesRead;
    public int countersRead;
    public int rules;
    Runnable whenRead = () -> {};

    private final Map<Cell, BlockShape> shapes = new HashMap<>();
    private final Map<Area, Integer> changes = new HashMap<>();

    FakeBlocks set(Cell cell, BlockShape shape) {
        shapes.put(cell, shape);
        changes.merge(cell.area(), 1, Integer::sum);
        return this;
    }

    FakeBlocks fill(Cell from, Cell to, BlockShape shape) {
        for (int x = from.x(); x <= to.x(); x++) {
            for (int y = from.y(); y <= to.y(); y++) {
                for (int z = from.z(); z <= to.z(); z++) {
                    set(new Cell(x, y, z), shape);
                }
            }
        }
        return this;
    }

    /** Full walls around this free space. */
    public FakeBlocks room(Cell from, Cell to) {
        fill(
                new Cell(from.x() - 1, from.y() - 1, from.z() - 1),
                new Cell(to.x() + 1, to.y() + 1, to.z() + 1),
                BlockShape.FULL);
        return fill(from, to, BlockShape.EMPTY);
    }

    @Override
    public int rules() {
        return rules;
    }

    @Override
    public int changes(Area area) {
        countersRead++;
        return notLoaded.contains(area) ? NOT_LOADED : changes.getOrDefault(area, 0);
    }

    @Override
    public BlockShape shape(Cell cell) {
        if (notLoaded.contains(cell.area())) {
            throw new IllegalStateException("not loaded: " + cell);
        }
        shapesRead++;
        whenRead.run();
        return shapes.getOrDefault(cell, BlockShape.EMPTY);
    }

    @Override
    public boolean openToSky(Cell cell) {
        for (int y = cell.y() + 1; y <= TOP; y++) {
            if (shapes.getOrDefault(new Cell(cell.x(), y, cell.z()), BlockShape.EMPTY) != BlockShape.EMPTY) {
                return false;
            }
        }
        return true;
    }
}
