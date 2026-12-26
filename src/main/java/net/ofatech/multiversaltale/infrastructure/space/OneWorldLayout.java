package net.ofatech.multiversaltale.infrastructure.space;

import java.util.LinkedHashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;

/**
 * Every area in one world: the body areas and the stations' grid near the middle, deep space far out along x. A block
 * in no body area and before deep space belongs to the stations' grid, which answers as deep space does not.
 */
public final class OneWorldLayout implements SpaceLayout {

    /** The blocks of the stations' grid. */
    public static final String STATIONS = "stations";

    /** Past this, along x or z, the grid gives no more spots. */
    public static final double GRID_END = 30_000;

    private static final double DEEP_X = 680_000;
    private static final double DEEP_FROM = 40_000;

    private static final Map<String, Vec> SHIPPED = Map.ofEntries(
            at("moon", 0, 0),
            at("io", -3_000, -5_000),
            at("europa", -4_500, -6_500),
            at("callisto", -2_500, -8_000),
            at("titan", -6_000, -8_200),
            at("earth", -10_000, 0),
            at("mars", 0, -5_000),
            at("venus", -2_000, 5_000),
            at("ceres", 0, -9_100),
            at("mercury", -2_000, 10_500),
            at("pluto", -10_000, 12_000),
            at("neptune", 25_000, 0),
            at("saturn", 0, 24_000),
            at("uranus", -30_000, 0),
            at("jupiter", 0, -25_000));

    private final String world;
    private final Map<String, Vec> middles = new LinkedHashMap<>();
    private final Map<String, Double> radii = new LinkedHashMap<>();

    public OneWorldLayout(String world, OpenSpace space) {
        this.world = world;
        double free = 0;
        for (String area : space.areas()) {
            double radius = space.areaRadius(area);
            Vec middle = SHIPPED.get(area);
            if (middle == null) {
                // A mod's or admin's body: a row of its own, past everything shipped.
                middle = new Vec(-50_000, 0, -free - radius);
                free += 2 * radius + 16;
            }
            middles.put(area, middle);
            radii.put(area, radius);
        }
    }

    private static Map.Entry<String, Vec> at(String body, double x, double z) {
        return Map.entry("multiversaltale:" + body, new Vec(x, 0, z));
    }

    /** Whether a circle on the grid stays clear of every body area and within the grid's end. */
    public boolean free(double x, double z, double radius) {
        return x + radius <= GRID_END
                && z + radius <= GRID_END
                && middles.keySet().stream()
                        .allMatch(area ->
                                new Vec(x, 0, z).minus(middles.get(area)).length() > radii.get(area) + radius);
    }

    @Override
    public Block block(String area, Vec local) {
        Vec middle = switch (area) {
            case OpenSpace.DEEP -> new Vec(DEEP_X, 0, 0);
            case STATIONS -> Vec.ZERO;
            default -> middles.get(area);
        };
        return new Block(world, middle.plus(local));
    }

    @Override
    public Local local(Block block) {
        Vec at = block.at();
        for (Map.Entry<String, Vec> area : middles.entrySet()) {
            Vec from = at.minus(area.getValue());
            if (Math.hypot(from.x(), from.z()) <= radii.get(area.getKey())) {
                return new Local(area.getKey(), from);
            }
        }
        return at.x() > DEEP_FROM
                ? new Local(OpenSpace.DEEP, at.minus(new Vec(DEEP_X, 0, 0)))
                : new Local(STATIONS, at);
    }
}
