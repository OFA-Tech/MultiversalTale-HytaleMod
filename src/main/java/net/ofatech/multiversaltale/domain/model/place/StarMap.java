package net.ofatech.multiversaltale.domain.model.place;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;

/** The order of the list of places: what goes around a body comes under it, nearest first. */
public final class StarMap {

    private static final int DEEPEST = 3;

    public record Entry(String id, int depth) {}

    private StarMap() {}

    /** Every id once, also where orbits go in a circle. */
    public static List<Entry> order(Collection<String> ids, Map<String, Orbit> orbits, Comparator<String> byName) {
        Map<String, List<String>> children = new HashMap<>();
        List<String> roots = new ArrayList<>();
        for (String id : ids) {
            Orbit orbit = orbits.get(id);
            if (orbit != null && ids.contains(orbit.around())) {
                children.computeIfAbsent(orbit.around(), parent -> new ArrayList<>())
                        .add(id);
            } else {
                roots.add(id);
            }
        }
        Comparator<String> nearest = Comparator.comparingDouble((String id) -> distance(orbits.get(id)))
                .thenComparing(byName);
        children.values().forEach(under -> under.sort(nearest));
        roots.sort(
                Comparator.comparing((String id) -> !children.containsKey(id)).thenComparing(byName));
        List<Entry> order = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        roots.forEach(root -> add(root, 0, children, seen, order));
        // What is left goes around itself and has no root.
        ids.stream().sorted(byName).forEach(id -> add(id, 0, children, seen, order));
        return order;
    }

    private static void add(
            String id, int depth, Map<String, List<String>> children, Set<String> seen, List<Entry> order) {
        if (seen.add(id)) {
            order.add(new Entry(id, Math.min(depth, DEEPEST)));
            children.getOrDefault(id, List.of()).forEach(child -> add(child, depth + 1, children, seen, order));
        }
    }

    private static double distance(Orbit orbit) {
        return orbit.distance() instanceof Fact.Known<Double> known ? known.value() : Double.POSITIVE_INFINITY;
    }
}
