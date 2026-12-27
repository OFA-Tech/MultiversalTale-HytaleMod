package net.ofatech.multiversaltale.application.room;

import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Room;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.domain.ports.system.Workers;

/** Closed-room searches use only whatever the Air Makers left of the world's search budget. */
final class ClosedSpaces {
    private static final int MOST_KEPT = 32;

    record Seed(String station, Cell cell) {}

    private record Answer(
            AirSearch.Geometry result, Room cells, Map<Area, Integer> readings, int rules, Machine.Limits limits) {
        boolean changed(AirBlocks blocks, Machine.Limits now) {
            return !limits.equals(now)
                    || rules != blocks.rules()
                    || readings.entrySet().stream().anyMatch(e -> blocks.changes(e.getKey()) != e.getValue());
        }
    }

    private final Map<String, LinkedHashMap<Seed, Answer>> spaces = new HashMap<>();
    /** First-cell open and unloaded outcomes are published for this tick only, never kept as rooms. */
    private final Map<Seed, AirSearch.Geometry> transientAnswers = new HashMap<>();

    private final LinkedHashSet<Seed> pending = new LinkedHashSet<>();
    private Seed seed;
    private AirSearch search;
    private FutureTask<Room> sorting;
    private int rules;
    private Machine.Limits startedWith;

    Optional<AirSearch.Geometry> answer(Seed at) {
        Answer found = find(at);
        return Optional.ofNullable(found == null ? transientAnswers.get(at) : found.result())
                .filter(result -> result.end() != AirSearch.End.NOT_LOADED);
    }

    void keep(Collection<Seed> feet, Collection<Seed> toSearch, AirBlocks blocks, Machine.Limits limits) {
        Set<String> occupied = feet.stream().map(Seed::station).collect(Collectors.toSet());
        Set<String> covered = toSearch.stream().map(Seed::station).collect(Collectors.toSet());
        spaces.keySet().retainAll(occupied);
        transientAnswers.clear();
        if (seed != null
                && (!covered.contains(seed.station()) || !startedWith.equals(limits) || rules != blocks.rules())) {
            stop();
        }
        pending.retainAll(toSearch);
        Map<Answer, Boolean> stale = new IdentityHashMap<>();
        for (Seed at : toSearch) {
            Answer found = find(at);
            if (found == null || stale.computeIfAbsent(found, answer -> answer.changed(blocks, limits))) {
                if (!at.equals(seed)) {
                    pending.add(at);
                }
            } else {
                pending.remove(at);
            }
        }
    }

    /** -1 when nobody needs a slice or sorting is still running off-thread. */
    int search(AirBlocks blocks, Machine.Limits limits, Workers workers, int most) {
        if (seed == null) {
            if (pending.isEmpty() || blocks.rules() == AirBlocks.NOT_ASKED) {
                return -1;
            }
            seed = pending.removeFirst();
            rules = blocks.rules();
            startedWith = limits;
            search = AirSearch.geometry(blocks, seed.cell(), limits.size(), limits.reach());
        }
        if (sorting != null) {
            if (!sorting.isDone()) {
                return -1;
            }
            if (sorting.state() == Future.State.SUCCESS) {
                use(sorting.resultNow(), blocks);
            }
            stop();
            return 0;
        }
        int visited = search.run(most);
        if (search.end().isPresent()) {
            if (search.hasCells()) {
                sorting = new FutureTask<>(search.sorting());
                workers.aside(sorting);
            } else {
                use(null, blocks);
                stop();
            }
        }
        return visited;
    }

    private void use(Room cells, AirBlocks blocks) {
        var result = search.geometryResult();
        if (result.end() != AirSearch.End.NOT_LOADED && (search.changed() || blocks.rules() != rules)) {
            return;
        }
        var station = spaces.computeIfAbsent(seed.station(), id -> new LinkedHashMap<>(16, 0.75f, true));
        station.entrySet().removeIf(entry -> entry.getValue().cells().has(seed.cell()));
        if (cells == null) {
            transientAnswers.put(seed, result);
            return;
        }
        station.put(seed, new Answer(result, cells, search.readings(), rules, startedWith));
        pending.removeIf(at -> at.station().equals(seed.station()) && cells.has(at.cell()));
        if (station.size() > MOST_KEPT) {
            station.pollFirstEntry();
        }
    }

    private Answer find(Seed at) {
        var station = spaces.get(at.station());
        if (station != null) {
            for (var entry : station.reversed().entrySet()) {
                if (entry.getValue().cells().has(at.cell())) {
                    return station.get(entry.getKey());
                }
            }
        }
        return null;
    }

    private void stop() {
        if (sorting != null) {
            sorting.cancel(false);
        }
        seed = null;
        search = null;
        sorting = null;
    }
}
