package net.ofatech.multiversaltale.application.sky;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The entries of all mods, changed by the admins' files. Safe to use from any thread. */
public final class SkyList<T> {

    private final Function<T, String> id;
    private final Log log;
    private final List<Added> added = new ArrayList<>();
    private final Set<PlaceCatalog.Problem> reported = new HashSet<>();
    private List<EntryChange<T>> changes = List.of();
    private EntryTable<T> table;

    public SkyList(Function<T, String> id, Log log) {
        this.id = id;
        this.log = log;
    }

    /** Entries added before {@link #start} are kept until then. */
    public synchronized Subscription add(String modId, int priority, T entry) {
        if (modId.isBlank()) {
            throw new IllegalArgumentException("modId needs a text");
        }
        Added one = new Added(modId, priority, entry);
        added.add(one);
        if (table != null) {
            one.enter(table);
            judge();
        }
        return () -> remove(one);
    }

    public synchronized void start(EntryTable<T> shared) {
        table = shared;
        added.forEach(one -> one.enter(shared));
    }

    public synchronized void stop() {
        added.forEach(Added::leave);
        added.clear();
        table = null;
    }

    /** Replaces the changes of all files. */
    synchronized void change(List<EntryChange<T>> files) {
        changes = List.copyOf(files);
        reported.clear();
    }

    /**
     * What is wrong with the changes, with the entries as they are now. Each problem is logged when it first shows. A change can
     * only be judged once all mods have added their entries, so reading the list reports nothing.
     */
    synchronized List<PlaceCatalog.Problem> judge() {
        if (table == null) {
            return List.of();
        }
        List<PlaceCatalog.Problem> wrong = new ArrayList<>();
        changed((file, reason) -> wrong.add(new PlaceCatalog.Problem(file, reason)));
        wrong.stream()
                .filter(problem -> !reported.contains(problem))
                .forEach(problem -> log.warn(problem.file() + " is ignored: " + problem.reason()));
        reported.clear();
        reported.addAll(wrong);
        return wrong;
    }

    /** Sorted by id. */
    public synchronized List<T> all() {
        return table == null ? List.of() : changed((file, reason) -> {});
    }

    private List<T> changed(BiConsumer<String, String> wrong) {
        Map<String, T> entries = new TreeMap<>();
        table.all().forEach(entry -> entries.put(id.apply(entry), entry));
        for (EntryChange<T> change : changes) {
            try {
                T entry = change.change().apply(Optional.ofNullable(entries.get(change.id())));
                if (entry != null) {
                    entries.put(change.id(), entry);
                } else if (entries.remove(change.id()) == null) {
                    wrong.accept(change.file(), "there is no entry " + change.id() + " to switch off");
                }
            } catch (IllegalArgumentException e) {
                wrong.accept(change.file(), e.getMessage());
            }
        }
        return List.copyOf(entries.values());
    }

    Optional<T> find(String wanted) {
        return all().stream().filter(entry -> id.apply(entry).equals(wanted)).findFirst();
    }

    private synchronized void remove(Added one) {
        if (added.remove(one)) {
            one.leave();
            judge();
        }
    }

    /** One entry of one mod. Not a record: the same entry added twice must be two. */
    private final class Added {

        private final String modId;
        private final int priority;
        private final T entry;
        private Subscription inTable = () -> {};

        Added(String modId, int priority, T entry) {
            this.modId = modId;
            this.priority = priority;
            this.entry = entry;
        }

        void enter(EntryTable<T> shared) {
            inTable = shared.put(modId, priority, entry);
        }

        void leave() {
            inTable.close();
        }
    }
}
