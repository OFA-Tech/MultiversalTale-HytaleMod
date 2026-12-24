package net.ofatech.multiversaltale.application.room;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.ofatech.multiversaltale.domain.model.room.LeakyBlocks;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

/** Which blocks hold air whatever their shape, and which never do: other mods first, then our list. */
public final class BlockRules {

    /** Mods come and go and admins change the list without telling us, so what we know is looked at again. */
    private static final Duration BETWEEN_CHECKS = Duration.ofSeconds(10);

    private final Clock clock;
    private final Map<Block, Tightness> known = new ConcurrentHashMap<>();
    /** Our own answer stands for these until other mods were asked. */
    private final Set<Block> notAsked = ConcurrentHashMap.newKeySet();

    private final AtomicBoolean asking = new AtomicBoolean();
    private final AtomicInteger version = new AtomicInteger();
    private volatile Sources sources;
    private volatile Instant nextCheck = Instant.MIN;

    public BlockRules(Clock clock) {
        this.clock = clock;
    }

    public void start(PlaceSettings settings, AirServices others) {
        sources = new Sources(settings, others);
    }

    /**
     * Never asks another mod, so it can be called while a lock is held.
     *
     * @param block the id of the block as it is now, for example of an open door
     * @param base the id of the block it is a state of
     */
    public Tightness of(String block, String base) {
        Block asked = new Block(block, base);
        Tightness answer = known.get(asked);
        if (answer != null) {
            return answer;
        }
        notAsked.add(asked);
        Tightness ours = ours(asked, sources);
        Tightness meanwhile = known.putIfAbsent(asked, ours);
        return meanwhile == null ? ours : meanwhile;
    }

    /** Another number whenever an answer has changed. Never negative. */
    public int version() {
        return version.get() & Integer.MAX_VALUE;
    }

    /** Whether other mods were asked about every block. If so, {@link #version} already counts their answers. */
    public boolean askedAll() {
        return notAsked.isEmpty();
    }

    /**
     * Asks other mods what is due. Call often, and never while a lock is held: a mod may ask us something in turn, or wait for
     * another world that does. While one world asks, the others go on without waiting.
     */
    public void askOthers() {
        Instant now = clock.now();
        boolean again = !now.isBefore(nextCheck);
        if (!again && notAsked.isEmpty() || !asking.compareAndSet(false, true)) {
            return;
        }
        try {
            if (again) {
                nextCheck = now.plus(BETWEEN_CHECKS);
            }
            List<Block> fresh = List.copyOf(notAsked);
            boolean changed = false;
            Set<Block> due = new HashSet<>(fresh);
            if (again) {
                due.addAll(known.keySet());
            }
            for (Block block : due) {
                Tightness answer = ask(block);
                changed |= known.put(block, answer) != answer;
            }
            if (changed) {
                version.incrementAndGet();
            }
            fresh.forEach(notAsked::remove);
        } finally {
            asking.set(false);
        }
    }

    private Tightness ask(Block block) {
        Sources from = sources;
        List<Tightness> answers = from == null ? List.of() : from.others().holdsAir(block.id());
        if (answers.contains(Tightness.NO)) {
            return Tightness.NO;
        }
        if (answers.contains(Tightness.YES)) {
            return Tightness.YES;
        }
        return ours(block, from);
    }

    private static Tightness ours(Block block, Sources from) {
        Set<String> added = from == null ? Set.of() : Set.copyOf(from.settings().leakyBlocks());
        return new LeakyBlocks(added).leaks(block.base()) ? Tightness.NO : Tightness.BY_SHAPE;
    }

    private record Block(String id, String base) {}

    private record Sources(PlaceSettings settings, AirServices others) {}
}
