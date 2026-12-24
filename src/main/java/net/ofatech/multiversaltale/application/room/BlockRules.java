package net.ofatech.multiversaltale.application.room;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
    private volatile Sources sources;
    private Instant nextCheck = Instant.MIN;
    private int version;

    public BlockRules(Clock clock) {
        this.clock = clock;
    }

    public void start(PlaceSettings settings, AirServices others) {
        sources = new Sources(settings, others);
    }

    /**
     * @param block the id of the block as it is now, for example of an open door
     * @param base the id of the block it is a state of
     */
    public Tightness of(String block, String base) {
        return known.computeIfAbsent(new Block(block, base), this::ask);
    }

    /** Another number whenever an answer has changed. Never negative. */
    public synchronized int version() {
        Instant now = clock.now();
        if (!now.isBefore(nextCheck)) {
            nextCheck = now.plus(BETWEEN_CHECKS);
            boolean changed = false;
            for (Map.Entry<Block, Tightness> entry : known.entrySet()) {
                Tightness answer = ask(entry.getKey());
                changed |= entry.setValue(answer) != answer;
            }
            if (changed) {
                version = version + 1 & Integer.MAX_VALUE;
            }
        }
        return version;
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
        Set<String> added = from == null ? Set.of() : Set.copyOf(from.settings().leakyBlocks());
        return new LeakyBlocks(added).leaks(block.base()) ? Tightness.NO : Tightness.BY_SHAPE;
    }

    private record Block(String id, String base) {}

    private record Sources(PlaceSettings settings, AirServices others) {}
}
