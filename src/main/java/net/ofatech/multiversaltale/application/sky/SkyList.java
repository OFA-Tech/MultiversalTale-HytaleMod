package net.ofatech.multiversaltale.application.sky;

import java.time.Duration;
import java.time.Instant;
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
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The entries of all mods, changed by the admins' files. Safe to use from any thread. */
public final class SkyList<T> {

    private final Function<T, String> id;
    private final Log log;
    private final List<Added> added = new ArrayList<>();
    private final Set<PlaceCatalog.Problem> reported = new HashSet<>();
    private List<EntryChange<T>> changes = List.of();
    private EntryTable<T> table;

    private static final Duration KEPT = Duration.ofSeconds(10);

    private final Optional<Clock> clock;
    private final Duration keptFor;
    private boolean serverStarted;
    private List<T> kept;
    private Instant keptAt;

    /** Every read builds the list anew. */
    public SkyList(Function<T, String> id, Log log) {
        this(id, log, Optional.empty(), KEPT);
    }

    /** A read is kept for 10 seconds; our own changes show at once. */
    public SkyList(Function<T, String> id, Log log, Clock clock) {
        this(id, log, Optional.of(clock), KEPT);
    }

    /** A read is kept this long; our own changes show at once. */
    public SkyList(Function<T, String> id, Log log, Clock clock, Duration keptFor) {
        this(id, log, Optional.of(clock), keptFor);
    }

    private SkyList(Function<T, String> id, Log log, Optional<Clock> clock, Duration keptFor) {
        this.id = id;
        this.log = log;
        this.clock = clock;
        this.keptFor = keptFor;
    }

    /** Entries added before {@link #start} are kept until then. */
    public synchronized Subscription add(String modId, int priority, T entry) {
        if (modId.isBlank()) {
            throw new IllegalArgumentException("modId needs a text");
        }
        Added one = new Added(modId, priority, entry);
        added.add(one);
        kept = null;
        if (table != null) {
            one.enter(table);
            judge();
        }
        return () -> remove(one);
    }

    public synchronized void start(EntryTable<T> shared) {
        table = shared;
        kept = null;
        added.forEach(one -> one.enter(shared));
    }

    /** Takes the entries out of the table again and keeps them for the next one. */
    synchronized void leave() {
        added.forEach(Added::leave);
        table = null;
        kept = null;
    }

    public synchronized void stop() {
        added.forEach(Added::leave);
        added.clear();
        table = null;
    }

    /** From now on every mod has added its entries. */
    public synchronized void serverStarted() {
        serverStarted = true;
        judge();
    }

    /** Replaces the changes of all files. */
    public synchronized void change(List<EntryChange<T>> files) {
        changes = List.copyOf(files);
        reported.clear();
        kept = null;
    }

    /**
     * What is wrong with the changes, with the entries as they are now. Each problem is logged when it first shows. A change can
     * only be judged once all mods have added their entries, so there is nothing to say before {@link #serverStarted}.
     */
    public synchronized List<PlaceCatalog.Problem> judge() {
        if (table == null || !serverStarted) {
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
        if (table == null) {
            return List.of();
        }
        if (clock.isEmpty()) {
            return changed((file, reason) -> {});
        }
        Instant now = clock.get().now();
        // Others can change the shared table without telling us, so what was read does not stay for long.
        if (kept == null || !now.isBefore(keptAt.plus(keptFor))) {
            kept = changed((file, reason) -> {});
            keptAt = now;
        }
        return kept;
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

    /** The mod whose entry of this id is in use, before the admins' files. */
    synchronized Optional<String> owner(String wanted) {
        return winner(wanted)
                .flatMap(winner -> added.stream()
                        .filter(one -> one.entry == winner)
                        .map(one -> one.modId)
                        .findFirst());
    }

    /** Whether this very entry is the one in use. */
    synchronized boolean wins(T entry) {
        return winner(id.apply(entry)).filter(winner -> winner == entry).isPresent();
    }

    private Optional<T> winner(String wanted) {
        return table == null
                ? Optional.empty()
                : table.all().stream()
                        .filter(entry -> id.apply(entry).equals(wanted))
                        .findFirst();
    }

    Optional<T> find(String wanted) {
        return all().stream().filter(entry -> id.apply(entry).equals(wanted)).findFirst();
    }

    private synchronized void remove(Added one) {
        if (added.remove(one)) {
            one.leave();
            kept = null;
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
            inTable = () -> {};
        }
    }
}
