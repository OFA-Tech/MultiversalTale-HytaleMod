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
import java.util.function.BiFunction;
import java.util.function.DoubleSupplier;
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
    /** What was handed to a world in an earlier run may still be waiting there. */
    private volatile int run;

    private final Failures failures = new Failures();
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
     * A tornado's column stands here, on the thread of that world: looks at a few random spots within its reach and
     * takes at most {@code most} leaves or wild plants from their top. A few spots and only the top, so that it costs
     * little and never reaches under a roof. What is refused is left; nothing waits for later.
     *
     * @return how many blocks were taken
     */
    int strip(Spot column, double reach, int most, BiFunction<Double, Double, OptionalDouble> ground) {
        String world = column.world();
        int taken = 0;
        try {
            if (!running || worlds.main().map(world::equals).orElse(true)) {
                return 0;
            }
            for (int spot = 0; spot < SPOTS && taken < most; spot++) {
                double angle = random.getAsDouble() * 2 * Math.PI;
                double far = reach * Math.sqrt(random.getAsDouble());
                double x = Math.floor(column.x() + Math.cos(angle) * far);
                double z = Math.floor(column.z() + Math.sin(angle) * far);
                if (Math.hypot(x + 0.5 - column.x(), z + 0.5 - column.z()) > reach) {
                    continue;
                }
                OptionalDouble top = ground.apply(x, z);
                if (top.isEmpty()) {
                    continue;
                }
                // Grass stands on the ground; leaves are the top themselves.
                for (int up = 1; up >= 0; up--) {
                    // Read before every block.
                    if (!settings.weatherBreaksBlocks()) {
                        return taken;
                    }
                    Spot block = new Spot(world, x, top.getAsDouble() + up, z);
                    if (!names.at(block).map(Crater::foliage).orElse(false)) {
                        continue;
                    }
                    NatureBlocks.Changed changed = blocks.remove(block);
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
            failures.report(log, "tornado " + world, "A tornado could not take leaves in " + world, e);
        }
        return taken;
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

    private void dig() {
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
        if (job == null) {
            jobs.computeIfPresent(world, (name, waiting) -> waiting.isEmpty() ? null : waiting);
            return;
        }
        // Read first: the world's thread is done with the job once this is false.
        if (job.handedOver.get() || clock.now().isBefore(job.notBefore)) {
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
        job.handedOver.set(true);
        worlds.weather(world, weather -> work(world, here, next));
    }

    private void work(String world, Queue<Job> here, Job job) {
        boolean goOn = false;
        try {
            // It may have waited for this thread across a restart or a reopening.
            goOn = job.run == run && worlds.opening(world) == job.opening && step(job);
        } finally {
            if (!goOn) {
                here.remove(job);
            }
            job.handedOver.set(false);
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
        private final AtomicBoolean handedOver = new AtomicBoolean();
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
