package net.ofatech.multiversaltale.fakes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;

public final class FakeSkyWorlds implements SkyWorlds {

    public boolean mainBroken;
    public boolean mainUnloaded;
    public final Map<String, String> forced = new HashMap<>();
    public final Map<String, String> configured = new HashMap<>();
    public final Map<String, Collection<PlayerId>> players = new HashMap<>();
    private final Set<String> known;
    public String main;
    public int forces;
    public final Map<String, Long> openings = new HashMap<>();
    public final List<String> open = new ArrayList<>();

    /** World work waits here while {@code queued}, as it does on a server, until {@link #run}. */
    public boolean queued;

    /** Run once: when work is handed over, or when a weather is being forced. */
    public Runnable onHandOver = () -> {};

    public Runnable onForce = () -> {};

    private final List<Runnable> queue = new ArrayList<>();
    public final Set<String> broken = new HashSet<>();

    /** True while a player's turn runs: inside the game's tick, where no block can change. */
    public boolean inTick;

    /** A turn inside a tick; what it handed to a world runs after it, unless {@code queued}. */
    public void tick(Runnable turn) {
        inTick = true;
        try {
            turn.run();
        } finally {
            inTick = false;
        }
        if (!queued) {
            run();
        }
    }

    /** True while handed-over work runs: the only place where a block can change. */
    private boolean onThread;

    public boolean canChange() {
        return onThread && !inTick;
    }

    /** As a world that takes no more work: missing, stopping or refusing. */
    public boolean refuses;

    private void onThread(Runnable work) {
        boolean before = onThread;
        onThread = true;
        try {
            work.run();
        } finally {
            onThread = before;
        }
    }

    public int waiting() {
        return queue.size();
    }

    /** As a closing world does with its tasks. */
    public void drop() {
        queue.clear();
    }

    public void run() {
        List<Runnable> waiting = List.copyOf(queue);
        queue.clear();
        waiting.forEach(this::onThread);
    }

    public void runOne() {
        onThread(queue.removeFirst());
    }

    public FakeSkyWorlds() {
        this("default");
    }

    public FakeSkyWorlds(String main, String... weathers) {
        this.main = main;
        this.known = Set.of(weathers);
    }

    @Override
    public Optional<String> main() {
        if (mainBroken) {
            throw new IllegalStateException("no main world");
        }
        return mainUnloaded ? Optional.empty() : Optional.of(main);
    }

    @Override
    public long opening(String world) {
        return openings.getOrDefault(world, 1L);
    }

    @Override
    public long seed() {
        return 7;
    }

    @Override
    public Collection<PlayerId> players(String world) {
        return players.getOrDefault(world, List.of());
    }

    @Override
    public Collection<String> all() {
        return List.copyOf(open);
    }

    @Override
    public void run(String world, Runnable work) {
        if (queued || inTick) {
            queue.add(work);
        } else {
            onThread(work);
        }
    }

    @Override
    public boolean weather(String world, Consumer<Weather> work) {
        if (broken.contains(world)) {
            throw new IllegalStateException("closing " + world);
        }
        if (refuses) {
            return false;
        }
        Runnable first = onHandOver;
        onHandOver = () -> {};
        first.run();
        Weather weather = new Weather() {
            @Override
            public Optional<String> forced() {
                return Optional.ofNullable(forced.get(world));
            }

            @Override
            public Optional<String> configured() {
                return Optional.ofNullable(configured.get(world));
            }

            @Override
            public boolean exists(String id) {
                return known.contains(id);
            }

            @Override
            public void force(Optional<String> id) {
                forces++;
                Runnable meanwhile = onForce;
                onForce = () -> {};
                meanwhile.run();
                id.ifPresentOrElse(value -> forced.put(world, value), () -> forced.remove(world));
            }
        };
        if (queued || inTick) {
            queue.add(() -> work.accept(weather));
        } else {
            onThread(() -> work.accept(weather));
        }
        return true;
    }
}
