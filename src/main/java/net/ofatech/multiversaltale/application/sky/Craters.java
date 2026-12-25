package net.ofatech.multiversaltale.application.sky;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.Crater;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.BlockNames;
import net.ofatech.multiversaltale.domain.ports.game.NatureBlocks;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler.ScheduledTask;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.place.OreBudget;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * What a meteor leaves where it crashed: a small crater with a little ore. Nothing of it is saved, so a crater that
 * cannot go on is dropped.
 */
public final class Craters {

    private static final int A_TICK = 8;
    /** Waiting craters of one world; further crashes leave nothing. */
    private static final int WAITING = 4;
    /** A crater refused this often before anything broke lies in a claim. */
    private static final int GIVE_UP = 5;
    /** Spots a tornado looks at in one step, two blocks each at most. */
    private static final int SPOTS = 8;

    private static final Duration BETWEEN = Duration.ofMillis(100);
    /** ControlCore asks for this after a refusal. */
    private static final Duration AFTER_REFUSAL = Duration.ofSeconds(1);
    /** Another mod that uses up the world's limit all this time would keep every crater behind waiting. */
    private static final Duration BUSY_FOR = Duration.ofSeconds(10);

    private final Predicate<String> byHand;
    private final SkyWorlds worlds;
    private final BlockNames names;
    private final OreBudget ore;
    private final Clock clock;
    private final DoubleSupplier random;

    private final Map<String, Queue<Job>> jobs = new ConcurrentHashMap<>();

    private PlaceSettings settings;
    private NatureBlocks blocks;
    private ScheduledTask digging = () -> {};
    private volatile boolean running;
    private volatile Predicate<Spot> watched = spot -> true;
    /** What was handed to a world in an earlier run may still be waiting there. */
    private volatile int run;

    /** Work handed to a world and not started by then is taken for lost: it can drop it without a word. */
    static final Duration LOST = Duration.ofSeconds(5);

    private static final Handed WORKING = new Handed(Instant.MAX);

    private final Failures failures = new Failures();
    /** A block change was asked for where none can be made. Nothing gets better, so no more are asked for. */
    private final AtomicBoolean misplaced = new AtomicBoolean();

    private Log log;

    public Craters(SkyRunner sky, SkyWorlds worlds, BlockNames names, OreBudget ore, Clock clock) {
        this(
                sky::startedByHand,
                worlds,
                names,
                ore,
                clock,
                () -> ThreadLocalRandom.current().nextDouble());
    }

    Craters(
            Predicate<String> byHand,
            SkyWorlds worlds,
            BlockNames names,
            OreBudget ore,
            Clock clock,
            DoubleSupplier random) {
        this.byHand = byHand;
        this.worlds = worlds;
        this.names = names;
        this.ore = ore;
        this.clock = clock;
        this.random = random;
    }

    /** Whether a player is close enough for a spot's blocks to change. */
    void watchedBy(Predicate<Spot> near) {
        watched = near;
    }

    void start(ModuleContext context) {
        context.capabilities()
                .find(PlaceSettings.class)
                .ifPresent(found -> context.capabilities()
                        .find(NatureBlocks.class)
                        .ifPresent(nature -> {
                            settings = found;
                            blocks = nature;
                            log = context.log();
                            run++;
                            misplaced.set(false);
                            jobs.clear();
                            running = true;
                            digging.cancel();
                            digging = context.scheduler().schedule(BETWEEN, BETWEEN, this::dig);
                        }));
    }

    int waitingWorlds() {
        return jobs.size();
    }

    void stop() {
        running = false;
        digging.cancel();
        jobs.clear();
    }

    /**
     * A tornado's column stands here, on a tick of that world: looks at a few random spots within its reach, and hands
     * over to take at most {@code most} leaves or wild plants from their top once the tick is over, since no block can
     * change during it. A few spots and only the top, so that it costs little and never reaches under a roof. What is
     * refused is left; nothing waits for later.
     *
     * @param stillThere whether the column is still the one that asked, asked again when the blocks are taken
     * @param took how many blocks were taken, on the world's thread; not called if the world drops the work
     * @return whether anything was handed over
     */
    boolean strip(
            Spot column,
            double reach,
            int most,
            BiFunction<Double, Double, OptionalDouble> ground,
            BooleanSupplier stillThere,
            IntConsumer took) {
        String world = column.world();
        try {
            if (!running
                    || misplaced.get()
                    || most <= 0
                    || !settings.weatherBreaksBlocks()
                    || !watched.test(column)
                    || worlds.main().map(world::equals).orElse(true)) {
                return false;
            }
            List<Spot> tops = new ArrayList<>();
            for (int spot = 0; spot < SPOTS; spot++) {
                double angle = random.getAsDouble() * 2 * Math.PI;
                double far = reach * Math.sqrt(random.getAsDouble());
                double x = Math.floor(column.x() + Math.cos(angle) * far);
                double z = Math.floor(column.z() + Math.sin(angle) * far);
                if (Math.hypot(x + 0.5 - column.x(), z + 0.5 - column.z()) <= reach) {
                    ground.apply(x, z).ifPresent(top -> tops.add(new Spot(world, x, top, z)));
                }
            }
            if (tops.isEmpty()) {
                return false;
            }
            int ours = run;
            long opening = worlds.opening(world);
            return worlds.weather(world, weather -> {
                int taken = 0;
                try {
                    if (ours == run && worlds.opening(world) == opening && stillThere.getAsBoolean()) {
                        taken = take(tops, most);
                    }
                } finally {
                    took.accept(taken);
                }
            });
        } catch (Throwable e) {
            failed(world, e);
            return false;
        }
    }

    private int take(List<Spot> tops, int most) {
        int taken = 0;
        try {
            for (int i = 0; i < tops.size() && taken < most; i++) {
                Spot top = tops.get(i);
                // Grass stands on the ground; leaves are the top themselves.
                for (int up = 1; up >= 0; up--) {
                    // Read before every block.
                    if (!running || !settings.weatherBreaksBlocks()) {
                        return taken;
                    }
                    Spot block = new Spot(top.world(), top.x(), top.y() + up, top.z());
                    if (!names.at(block).map(Crater::foliage).orElse(false)) {
                        continue;
                    }
                    NatureBlocks.Changed changed = blocks.remove(block);
                    if (changed == NatureBlocks.Changed.WRONG_THREAD) {
                        wrongThread();
                        return taken;
                    }
                    if (changed == NatureBlocks.Changed.OFF || changed == NatureBlocks.Changed.NOT_LOADED) {
                        return taken;
                    }
                    if (changed == NatureBlocks.Changed.DONE) {
                        taken++;
                    }
                    break;
                }
            }
        } catch (Throwable e) {
            failed(tops.getFirst().world(), e);
        }
        return taken;
    }

    private void failed(String world, Throwable e) {
        failures.report(log, "tornado " + world, "A tornado could not take leaves in " + world, e);
    }

    /** Never a normal refusal: we asked for a change where none can be made. */
    private void wrongThread() {
        if (misplaced.compareAndSet(false, true)) {
            log.warn("A block change of the weather was asked for during a tick or from another thread, so no block"
                    + " changes until a restart. This is a fault of MultiversalTale, please report it");
        }
    }

    /** A meteor crashed here, on the thread of that world. */
    void hit(Spot at) {
        if (!running || !settings.weatherBreaksBlocks()) {
            return;
        }
        String world = at.world();
        Job job = new Job(at, run, worlds.opening(world), byHand.test(world));
        jobs.compute(world, (name, waiting) -> {
            Queue<Job> here = waiting == null ? new ConcurrentLinkedQueue<>() : waiting;
            if (here.size() < WAITING) {
                here.add(job);
            }
            return here;
        });
    }

    private record Handed(Instant at) {}

    private void dig() {
        if (misplaced.get()) {
            jobs.clear();
            return;
        }
        jobs.forEach((world, here) -> {
            try {
                dig(world, here);
                failures.worked(world);
            } catch (Throwable e) {
                failures.report(log, world, "A crater in " + world + " failed", e);
            }
        });
    }

    private void dig(String world, Queue<Job> here) {
        Job job = here.peek();
        // The world was closed, maybe opened again: what was left of the crater is forgotten.
        if (job != null && (!worlds.all().contains(world) || worlds.opening(world) != job.opening)) {
            here.clear();
            job = null;
        }
        // Nothing is made up later.
        if (job != null && !watched.test(job.at)) {
            here.remove(job);
            job = null;
        }
        if (job == null) {
            jobs.computeIfPresent(world, (name, waiting) -> waiting.isEmpty() ? null : waiting);
            return;
        }
        // Read first: the world's thread is done with the job once this is false.
        Handed waiting = job.handed.get();
        Instant now = clock.now();
        if (waiting == WORKING
                || waiting != null && now.isBefore(waiting.at().plus(LOST))
                || now.isBefore(job.notBefore)
                // It may have started just now.
                || !job.handed.compareAndSet(waiting, null)) {
            return;
        }
        // Here and not on the world's thread, because the count is a file.
        if (job.toBreak.isEmpty() && job.toPlace == null) {
            job.toPlace = new ArrayDeque<>();
            if (settings.weatherBreaksBlocks()) {
                job.toPlace = oreFor(job);
            }
            if (job.toPlace.isEmpty()) {
                here.remove(job);
                return;
            }
        }
        Job next = job;
        Handed mine = new Handed(now);
        job.handed.set(mine);
        if (!worlds.weather(world, weather -> work(world, here, next, mine))) {
            job.handed.compareAndSet(mine, null);
        }
    }

    private void work(String world, Queue<Job> here, Job job, Handed mine) {
        // Given up on and handed over again: the newer one does it.
        if (!job.handed.compareAndSet(mine, WORKING)) {
            return;
        }
        boolean goOn = false;
        try {
            // It may have waited for this thread across a restart or a reopening.
            goOn = job.run == run && worlds.opening(world) == job.opening && step(job);
        } finally {
            if (!goOn) {
                here.remove(job);
            }
            job.handed.set(null);
        }
    }

    /** Up to {@link #A_TICK} changes; false once the crater is finished or given up. */
    private boolean step(Job job) {
        for (int done = 0; done < A_TICK; ) {
            // Read before every block.
            if (!running || !settings.weatherBreaksBlocks()) {
                return false;
            }
            NatureBlocks.Changed changed;
            Spot next = job.toBreak.peek();
            if (next != null) {
                Optional<String> name = names.at(next);
                if (name.isEmpty()) {
                    return false;
                }
                if (!Crater.natural(name.get())) {
                    job.toBreak.poll();
                    continue;
                }
                changed = blocks.remove(next);
                if (changed == NatureBlocks.Changed.DONE || changed == NatureBlocks.Changed.REFUSED) {
                    job.toBreak.poll();
                    if (Crater.floor(job.at, next)) {
                        if (changed == NatureBlocks.Changed.DONE) {
                            job.floor.add(next);
                        } else {
                            job.noOre = true;
                        }
                    }
                }
            } else if (job.toPlace == null) {
                // The ore is decided on the next tick.
                return true;
            } else {
                Ore placed = job.toPlace.peek();
                if (placed == null) {
                    return false;
                }
                changed = blocks.place(placed.at(), placed.id());
                if (changed == NatureBlocks.Changed.DONE || changed == NatureBlocks.Changed.REFUSED) {
                    job.toPlace.poll();
                }
            }
            if (changed != NatureBlocks.Changed.BUSY) {
                job.busySince = null;
            }
            switch (changed) {
                case DONE -> {
                    done++;
                    job.broke = true;
                }
                case BUSY -> {
                    if (job.busySince == null) {
                        job.busySince = clock.now();
                    }
                    return clock.now().isBefore(job.busySince.plus(BUSY_FOR));
                }
                case REFUSED -> {
                    job.notBefore = clock.now().plus(AFTER_REFUSAL);
                    return job.broke || ++job.refusals < GIVE_UP;
                }
                case WRONG_THREAD -> {
                    wrongThread();
                    return false;
                }
                case NOT_LOADED, OFF -> {
                    return false;
                }
            }
        }
        return true;
    }

    /** One to three blocks on the floor; the count is saved before the first of them is placed. */
    private Deque<Ore> oreFor(Job job) {
        Deque<Ore> found = new ArrayDeque<>();
        if (job.byHand || job.noOre || job.floor.isEmpty() || !ore.take(clock.now())) {
            return found;
        }
        int count = Math.min(job.floor.size(), 1 + (int) (random.getAsDouble() * 3));
        for (int i = 0; i < count; i++) {
            double kind = random.getAsDouble();
            found.add(new Ore(
                    job.floor.get(i),
                    kind < 0.8 ? "Ore_Iron_Stone" : kind < 0.95 ? "Ore_Silver_Stone" : "Ore_Gold_Stone"));
        }
        return found;
    }

    private record Ore(Spot at, String id) {}

    private static final class Job {

        private final Spot at;
        private final int run;
        private final long opening;
        private final boolean byHand;
        private final Deque<Spot> toBreak;
        private final List<Spot> floor = new ArrayList<>();
        final AtomicReference<Handed> handed = new AtomicReference<>();
        private volatile Instant notBefore = Instant.EPOCH;
        private Instant busySince;
        private boolean noOre;
        private boolean broke;
        private int refusals;
        private Deque<Ore> toPlace;

        private Job(Spot at, int run, long opening, boolean byHand) {
            this.at = at;
            this.run = run;
            this.opening = opening;
            this.byHand = byHand;
            toBreak = new ArrayDeque<>(Crater.blocks(at));
        }
    }
}
