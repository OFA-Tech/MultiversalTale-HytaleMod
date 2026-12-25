package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.domain.ports.place.WorldJumps;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.infrastructure.persistence.OwnerFiles;

/**
 * Each place gets rules of its own, Hytale's with other movement numbers, so that Hytale itself gives them to a player
 * on every join, respawn and game mode change, and counts landing damage with them.
 */
public final class HytaleJumps implements WorldJumps {

    private static final String PREFIX = "MT_Jumps_";
    static final String HYTALES = "Default";

    /** A movement file of Hytale's: its name, its jump speed and the three landing speeds. */
    record Numbers(String id, double jump, double landing, double rolledOff, double rolledLess) {}

    interface Game {
        /** What Hytale's own world rules use. */
        Numbers normal();

        /** @return false if Hytale refused either file */
        boolean load(String id, String movementParent, String movementJson, String rulesJson);

        /**
         * @param changed the players who are there have not heard of these numbers yet
         * @param told run once they have
         */
        void use(String world, String id, boolean changed, Runnable told);

        /** Takes {@code id} out of the world again, if it has it. No {@link #use} changes a world after this. */
        void leave(String world, String id);
    }

    private final Game game;
    private final Log log;
    private final Executor aside;
    private final Set<String> refused = new HashSet<>();
    private final Set<String> broken = new HashSet<>();
    private final Map<String, Numbers> loaded = new ConcurrentHashMap<>();
    /** Never back: Hytale builds a new plugin, and with it a new one of these, each time it loads the mod. */
    private volatile boolean released;

    private final Map<String, Numbers> told = new ConcurrentHashMap<>();

    public HytaleJumps(Log log) {
        this(new HytaleJumpRules(log), log, ownThread());
    }

    /** @param aside must not be a world's thread, nor make one wait: see {@link #set} */
    HytaleJumps(Game game, Log log, Executor aside) {
        this.game = game;
        this.log = log;
        this.aside = aside;
    }

    private static Executor ownThread() {
        ThreadPoolExecutor thread =
                new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
                    Thread jumps = new Thread(task, "MultiversalTale jumps");
                    jumps.setDaemon(true);
                    return jumps;
                });
        thread.allowCoreThreadTimeOut(true);
        return thread;
    }

    /**
     * Runs {@code save} while a world that has our rules names Hytale's, so that no saved file names ours, not even the
     * one of a server that is killed.
     */
    static <T> T savedWithHytales(Supplier<String> rules, Consumer<String> setRules, Supplier<T> save) {
        String now = rules.get();
        if (!now.startsWith(PREFIX)) {
            return save.get();
        }
        setRules.accept(HYTALES);
        try {
            return save.get();
        } finally {
            setRules.accept(now);
        }
    }

    /** The worlds in this folder that carry our file. */
    public static List<String> ours(Path worlds) {
        File[] folders = worlds.toFile().listFiles(folder -> OwnerFiles.isIn(folder.toPath()));
        return folders == null
                ? List.of()
                : Arrays.stream(folders).map(File::getName).toList();
    }

    /** The jump another mod made of Hytale's, say half of it, made of ours. */
    static float kept(float now, float normal, float wanted) {
        return normal > 0 ? wanted * (now / normal) : wanted;
    }

    /**
     * A saved world names its rules, and Hytale does not load a world that names rules it does not know. So they are
     * loaded, with Hytale's own numbers, before it reads the worlds. On the caller's thread, which must not be a
     * world's.
     */
    public synchronized void preload(Collection<String> worlds) {
        for (String world : worlds) {
            if (!loaded.containsKey(world)) {
                ready(world, 1);
            }
        }
    }

    /** {@link #preload} for a mod that is loaded while the server runs. */
    public void preloadAside(Runnable preload) {
        aside.execute(preload);
    }

    /**
     * Hytale holds its asset lock while a world's thread runs, and loading rules takes it for writing: on a world's
     * thread that would wait for itself for ever. So everything happens aside.
     */
    @Override
    public void set(String world, double speedScale) {
        aside.execute(() -> apply(world, speedScale));
    }

    /** Not synchronized: the lock is held while assets load, and the caller may be a world's thread. */
    @Override
    public void release() {
        released = true;
        loaded.keySet().forEach(world -> game.leave(world, PREFIX + world));
    }

    private synchronized void apply(String world, double speedScale) {
        if (released) {
            return;
        }
        try {
            Numbers wanted = ready(world, speedScale);
            if (wanted != null) {
                game.use(world, PREFIX + world, !wanted.equals(told.get(world)), () -> told.put(world, wanted));
                broken.remove(world);
            }
        } catch (Throwable e) {
            if (broken.add(world)) {
                log.error("The jump of " + world + " could not be set", e);
            }
        }
    }

    /** @return the numbers now loaded for this world, or null if Hytale refused them */
    private Numbers ready(String world, double speedScale) {
        Numbers normal = game.normal();
        Numbers wanted = new Numbers(
                normal.id(),
                normal.jump() * speedScale,
                normal.landing() * speedScale,
                normal.rolledOff() * speedScale,
                normal.rolledLess() * speedScale);
        if (!wanted.equals(loaded.get(world)) && !load(PREFIX + world, wanted)) {
            if (refused.add(world)) {
                log.warn("Hytale refused the jump rules of " + world + ", so it keeps its own");
            }
            return null;
        }
        loaded.put(world, wanted);
        refused.remove(world);
        return wanted;
    }

    private boolean load(String id, Numbers numbers) {
        String movement = String.format(
                Locale.ROOT,
                "{\"JumpForce\":%.4f,\"MinFallSpeedToEngageRoll\":%.4f,\"MaxFallSpeedRollFullMitigation\":%.4f,"
                        + "\"MaxFallSpeedToEngageRoll\":%.4f}",
                numbers.jump(),
                numbers.landing(),
                numbers.rolledOff(),
                numbers.rolledLess());
        String rules = "{\"Player\":{\"MovementConfig\":\"" + id + "\"}}";
        return game.load(id, numbers.id(), movement, rules);
    }
}
