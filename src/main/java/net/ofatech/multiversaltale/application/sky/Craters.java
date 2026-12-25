package net.ofatech.multiversaltale.application.sky;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;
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

    private static final Duration BETWEEN = Duration.ofMillis(100);
    /** ControlCore asks for this after a refusal. */
    private static final Duration AFTER_REFUSAL = Duration.ofSeconds(1);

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
                            running = true;
                            digging.cancel();
                            digging = context.scheduler().schedule(BETWEEN, BETWEEN, this::dig);
                        }));
    }

    void stop() {
        running = false;
        digging.cancel();
        jobs.clear();
    }

    /** A meteor crashed here, on the thread of that world. */
    void hit(Spot at) {
        if (!running || !settings.weatherBreaksBlocks()) {
            return;
        }
        String world = at.world();
        Queue<Job> here = jobs.computeIfAbsent(world, name -> new ConcurrentLinkedQueue<>());
        if (here.size() < WAITING) {
            here.add(new Job(at, worlds.opening(world), byHand.test(world)));
        }
    }

    private void dig() {
        jobs.forEach((world, here) -> {
            Job job = here.peek();
            if (job == null) {
                return;
            }
            // The world was closed, maybe opened again: what was left of the crater is forgotten.
            if (!worlds.all().contains(world) || worlds.opening(world) != job.opening) {
                here.clear();
                return;
            }
            if (!clock.now().isBefore(job.notBefore) && job.handedOver.compareAndSet(false, true)) {
                worlds.weather(world, weather -> work(here, job));
            }
        });
    }

    private void work(Queue<Job> here, Job job) {
        boolean goOn = false;
        try {
            goOn = step(job);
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
            } else {
                if (job.toPlace == null) {
                    job.toPlace = oreFor(job);
                }
                Ore placed = job.toPlace.peek();
                if (placed == null) {
                    return false;
                }
                changed = blocks.place(placed.at(), placed.id());
                if (changed == NatureBlocks.Changed.DONE || changed == NatureBlocks.Changed.REFUSED) {
                    job.toPlace.poll();
                }
            }
            switch (changed) {
                case DONE -> {
                    done++;
                    job.broke = true;
                }
                case BUSY -> {
                    return true;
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
        private final long opening;
        private final boolean byHand;
        private final Deque<Spot> toBreak;
        private final List<Spot> floor = new ArrayList<>();
        private final AtomicBoolean handedOver = new AtomicBoolean();
        private volatile Instant notBefore = Instant.EPOCH;
        private boolean noOre;
        private boolean broke;
        private int refusals;
        private Deque<Ore> toPlace;

        private Job(Spot at, long opening, boolean byHand) {
            this.at = at;
            this.opening = opening;
            this.byHand = byHand;
            toBreak = new ArrayDeque<>(Crater.blocks(at));
        }
    }
}
