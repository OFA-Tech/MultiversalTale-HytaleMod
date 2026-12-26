package net.ofatech.multiversaltale.infrastructure.space;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonAreaStore;

/**
 * Every area in one world: the body areas and the stations' grid near the middle, deep space far out along x. A block
 * in no body area and before deep space belongs to the stations' grid, which answers as deep space does not.
 */
public final class OneWorldLayout implements SpaceLayout {

    /** Past this, along x or z, the grid gives no more spots. */
    public static final double GRID_END = 30_000;

    private static final double DEEP_X = 680_000;
    private static final double DEEP_FROM = 40_000;

    /**
     * The shipped bodies. Their rooms never change and never touch, so what is built in one stays in it whatever the
     * sheets come to say.
     */
    private static final Map<String, JsonAreaStore.Area> SHIPPED = Map.ofEntries(
            at("moon", 0, 0, 900),
            at("io", -3_000, -5_000, 900),
            at("europa", -4_500, -6_500, 900),
            at("callisto", -2_500, -8_000, 1_100),
            at("titan", -6_000, -8_200, 1_100),
            at("earth", -10_000, 0, 7_000),
            at("mars", 0, -5_000, 2_000),
            at("venus", -2_000, 5_000, 2_000),
            at("ceres", 0, -9_100, 800),
            at("mercury", -2_000, 10_500, 1_500),
            at("pluto", -10_000, 12_000, 1_500),
            at("neptune", 25_000, 0, 7_000),
            at("saturn", 0, 24_000, 11_000),
            at("uranus", -30_000, 0, 8_000),
            at("jupiter", 0, -25_000, 13_000));

    /** Added bodies stand in a row of their own, past everything shipped. */
    private static final double ADDED_X = -50_000;

    private static final double ADDED_ROOM = 8_000;

    private final String world;
    private final Map<String, JsonAreaStore.Area> areas = new LinkedHashMap<>(SHIPPED);

    public OneWorldLayout(String world, OpenSpace space, JsonAreaStore saved, Log log) {
        this.world = world;
        // A missing body keeps its place, so these are all taken whether or not their body is there.
        areas.putAll(saved.all());
        for (String body : space.areas()) {
            double wanted = space.areaRadius(body);
            JsonAreaStore.Area area = areas.get(body);
            if (area == null) {
                double room = Math.min(wanted, ADDED_ROOM);
                double end = saved.all().values().stream()
                        .mapToDouble(one -> one.z() - one.room())
                        .reduce(0, Math::min);
                area = new JsonAreaStore.Area(ADDED_X, end - 16 - room, room);
                if (!saved.keep(body, area)) {
                    log.warn("Open space: " + body + " gets no area, because its place cannot be saved");
                    continue;
                }
                areas.put(body, area);
            }
            if (space.radius(body) >= area.room() - 16) {
                log.warn("Open space: " + body + " is too wide for the " + Math.round(area.room())
                        + " blocks of room it has, so it gets no area");
            } else if (wanted > area.room()) {
                log.warn("Open space: the area of " + body + " would be " + Math.round(wanted)
                        + " blocks in radius, but there is room for " + Math.round(area.room())
                        + ". It stays at that, so nothing built moves; farther out counts as open space");
            }
        }
    }

    private static Map.Entry<String, JsonAreaStore.Area> at(String body, double x, double z, double room) {
        return Map.entry("multiversaltale:" + body, new JsonAreaStore.Area(x, z, room));
    }

    private static Vec middle(JsonAreaStore.Area area) {
        return new Vec(area.x(), 0, area.z());
    }

    @Override
    public double room(String area) {
        JsonAreaStore.Area own = areas.get(area);
        return own == null ? 0 : own.room();
    }

    @Override
    public boolean free(double x, double z, double radius) {
        return x + radius <= GRID_END
                && z + radius <= GRID_END
                && areas.values().stream()
                        .allMatch(area -> new Vec(x, 0, z).minus(middle(area)).length() > area.room() + radius);
    }

    @Override
    public Optional<Block> block(String area, Vec local) {
        JsonAreaStore.Area own = areas.get(area);
        Vec from = switch (area) {
            case OpenSpace.DEEP -> new Vec(DEEP_X, 0, 0);
            case OpenSpace.STATIONS -> Vec.ZERO;
            default -> own == null ? null : middle(own);
        };
        return Optional.ofNullable(from).map(middle -> new Block(world, middle.plus(local)));
    }

    @Override
    public Optional<Local> local(Block block) {
        Vec at = block.at();
        for (Map.Entry<String, JsonAreaStore.Area> area : areas.entrySet()) {
            Vec from = at.minus(middle(area.getValue()));
            if (Math.hypot(from.x(), from.z()) <= area.getValue().room()) {
                return Optional.of(new Local(area.getKey(), from));
            }
        }
        // Out where added bodies stand, but in none that is known: their places could not be read or saved.
        if (at.x() <= ADDED_X + ADDED_ROOM) {
            return Optional.empty();
        }
        return Optional.of(
                at.x() > DEEP_FROM
                        ? new Local(OpenSpace.DEEP, at.minus(new Vec(DEEP_X, 0, 0)))
                        : new Local(OpenSpace.STATIONS, at));
    }
}
