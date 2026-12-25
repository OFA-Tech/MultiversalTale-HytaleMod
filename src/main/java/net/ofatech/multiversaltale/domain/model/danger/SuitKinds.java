package net.ofatech.multiversaltale.domain.model.danger;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.ModIds;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The suits of this server: our basic one and those of other mods. Safe to use from any thread. */
public final class SuitKinds {

    private static final String BASIC_ITEM = "MT_Space_Suit";
    private static final double MOST_GAS = 86_400;

    private final Log log;
    private final List<Added> added = new CopyOnWriteArrayList<>();
    private volatile EntryTable<SuitKind> shared;

    public SuitKinds(Log log) {
        this.log = log;
        SuitKind basic = new SuitKind(BASIC_ITEM, SuitKind.Slot.CHEST, Suit.BASIC_COVERS, Suit.BASIC_GAS, true);
        added.add(new Added("multiversaltale", 0, basic));
    }

    /** Enters every suit into the table admins see, also those added later. */
    public synchronized void start(EntryTable<SuitKind> table) {
        shared = table;
        added.forEach(one -> one.shared = table.put(one.modId, one.priority, one.kind));
    }

    public synchronized void stop() {
        shared = null;
        added.forEach(one -> one.shared.close());
    }

    /**
     * If two mods add the same item, the higher priority wins, then the mod id that comes first in the alphabet.
     *
     * @return close it to take the suit out again; it then protects nothing
     */
    public Subscription register(String modId, int priority, SuitKind kind) {
        String refusal = refusal(modId, kind);
        if (refusal != null) {
            log.warn("A suit of " + modId + " is refused: " + refusal);
            return () -> {};
        }
        // Not a record: the same suit added twice must be two.
        Added one = new Added(modId, priority, kind);
        synchronized (this) {
            added.add(one);
            if (shared != null) {
                one.shared = shared.put(modId, priority, kind);
            }
        }
        return () -> remove(one);
    }

    private synchronized void remove(Added one) {
        if (added.removeIf(other -> other == one)) {
            one.shared.close();
        }
    }

    /** The suit this item is. */
    public Optional<SuitKind> of(String item) {
        EntryTable<SuitKind> table = shared;
        if (table != null) {
            return table.all().stream().filter(kind -> kind.item().equals(item)).findFirst();
        }
        return added.stream()
                .filter(one -> one.kind.item().equals(item))
                .min(Comparator.<Added>comparingInt(one -> one.priority)
                        .reversed()
                        .thenComparing(one -> one.modId))
                .map(one -> one.kind);
    }

    private static String refusal(String modId, SuitKind kind) {
        if (modId == null || modId.isBlank()) {
            return "the mod id needs a text";
        }
        if (ModIds.OURS.equals(modId)) {
            return ModIds.REFUSED;
        }
        if (kind == null || kind.item() == null || kind.item().isBlank() || kind.slot() == null) {
            return "it needs an item and a slot";
        }
        if (kind.item().equals(BASIC_ITEM)) {
            return BASIC_ITEM + " is ours";
        }
        if (!(kind.gas() >= 0 && kind.gas() <= MOST_GAS)) {
            return "gas must be from 0 to 86400 seconds, not " + kind.gas();
        }
        for (var cover : kind.covers().entrySet()) {
            double share = cover.getValue();
            if (!(share >= 0 && share <= 1)) {
                return "the cover of " + cover.getKey() + " must be from 0 to 1, not " + share;
            }
            if (cover.getKey().equals(Danger.AIR.id()) && share != 0 && share != 1) {
                return "the cover of air must be 0 or 1, because breath is on or off";
            }
        }
        return null;
    }

    private static final class Added {

        private final String modId;
        private final int priority;
        private final SuitKind kind;
        private Subscription shared = () -> {};

        Added(String modId, int priority, SuitKind kind) {
            this.modId = modId;
            this.priority = priority;
            this.kind = kind;
        }
    }
}
