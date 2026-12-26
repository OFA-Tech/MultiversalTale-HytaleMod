package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.domain.ports.place.WorldJumps;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * A place's world gets rules of ours, Hytale's with other movement numbers, so that Hytale itself gives them to a player
 * on every join, respawn and game mode change, and counts landing damage with them.
 *
 * <p>Loading world rules makes Hytale reset the movement of every player on the server, which takes away what other
 * mods gave. So a fixed set of rules is loaded before anybody is there, and afterwards only the movement file of one
 * that no world uses is loaded again, which resets nobody.
 */
public final class HytaleJumps implements WorldJumps {

    static final String PREFIX = "MT_Jumps_";
    static final String HYTALES = "Default";
    /** Worlds with the same numbers share one. */
    static final int SPARES = 32;

    /** A movement file of Hytale's: its name, its jump speed and the three landing speeds. */
    record Numbers(String id, double jump, double landing, double rolledOff, double rolledLess) {}

    interface Game {
        /** What Hytale's own world rules use. */
        Numbers normal();

        /**
         * False if a world's config could be saved naming our rules, and then it does not load without this mod.
         */
        boolean savesClean();

        /** Resets the players of the worlds that use this file, and nobody else. @return false if Hytale refused it */
        boolean loadMovement(String id, String parent, String json);

        /** Resets every player on the server. @return false if Hytale refused it */
        boolean loadRules(String id, String json);

        /** Whether the world has rules that are neither Hytale's nor ours. */
        boolean foreign(String world);

        /** Whether a world has these rules now. */
        boolean inUse(String id);

        /**
         * @param changed the players who are there have not heard of these numbers yet
         * @param told run once they have
         * @param failed run instead if the world could not be given them
         */
        void use(String world, String id, boolean changed, Runnable told, Consumer<Throwable> failed);

        /** Takes our rules out of the world again, if it has any. No {@link #use} changes a world after this. */
        void leave(String world);
    }

    private final Game game;
    private final Log log;
    private final Executor aside;
    private final Set<String> broken = ConcurrentHashMap.newKeySet();
    /** The numbers in each of our rules that loaded, by its id. */
    private final Map<String, Numbers> spares = new LinkedHashMap<>();
    /** The rules each world was last given. */
    private final Map<String, String> given = new ConcurrentHashMap<>();
    /** What each world's players have heard. */
    private final Map<String, Numbers> told = new ConcurrentHashMap<>();

    /** The jump of each world that has its landing speeds. */
    private final Map<String, Double> scales = new ConcurrentHashMap<>();

    private final List<String> said = new CopyOnWriteArrayList<>();
    /** Never back: Hytale builds a new plugin, and with it a new one of these, each time it loads the mod. */
    private volatile boolean released;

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

    /**
     * Loads our rules, with Hytale's own numbers. Only while nobody is on the server, and before Hytale reads the saved
     * worlds: it does not load one that names rules it does not know.
     */
    public synchronized void preload() {
        Numbers normal = game.normal();
        for (int i = 1; i <= SPARES; i++) {
            String id = PREFIX + i;
            if (game.loadMovement(id, normal.id(), movement(normal))
                    && game.loadRules(id, "{\"Player\":{\"MovementConfig\":\"" + id + "\"}}")) {
                spares.put(id, normal);
            } else {
                say("Hytale refused our jump rules " + id);
            }
        }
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
        scales.clear();
        given.keySet().forEach(game::leave);
    }

    @Override
    public double scale(String world) {
        return game.foreign(world) ? 1 : scales.getOrDefault(world, 1.0);
    }

    private synchronized void apply(String world, double speedScale) {
        if (released) {
            return;
        }
        try {
            if (!game.savesClean()) {
                say("The jumps are left as they are: MultiversalTale cannot keep its rules out of the saved worlds. "
                        + "Either it was loaded into a running server, and a restart helps, or another mod changed how "
                        + "worlds are saved.");
                return;
            }
            Numbers normal = game.normal();
            Numbers wanted = new Numbers(
                    normal.id(),
                    normal.jump(),
                    normal.landing() * speedScale,
                    normal.rolledOff() * speedScale,
                    normal.rolledLess() * speedScale);
            String id = rulesWith(wanted);
            if (id == null) {
                return;
            }
            given.put(world, id);
            game.use(
                    world,
                    id,
                    !wanted.equals(told.get(world)),
                    () -> {
                        told.put(world, wanted);
                        scales.put(world, speedScale);
                        broken.remove(world);
                    },
                    e -> failed(world, e));
        } catch (Throwable e) {
            failed(world, e);
        }
    }

    /** @return rules that hold these numbers, or null if there are none to be had */
    private String rulesWith(Numbers wanted) {
        for (Map.Entry<String, Numbers> spare : spares.entrySet()) {
            if (spare.getValue().equals(wanted)) {
                return spare.getKey();
            }
        }
        for (Map.Entry<String, Numbers> spare : spares.entrySet()) {
            String id = spare.getKey();
            if (!given.containsValue(id) && !game.inUse(id)) {
                if (!game.loadMovement(id, wanted.id(), movement(wanted))) {
                    say("Hytale refused the numbers for a jump, so a world keeps its own");
                    return null;
                }
                spare.setValue(wanted);
                return id;
            }
        }
        say("No jump rules of ours are free, so a world keeps its own until the server restarts");
        return null;
    }

    private void failed(String world, Throwable e) {
        if (broken.add(world)) {
            log.error("The jump of " + world + " could not be set", e);
        }
    }

    private void say(String warning) {
        if (!said.contains(warning)) {
            said.add(warning);
            log.warn(warning);
        }
    }

    private static String movement(Numbers numbers) {
        return String.format(
                Locale.ROOT,
                "{\"JumpForce\":%.4f,\"MinFallSpeedToEngageRoll\":%.4f,\"MaxFallSpeedRollFullMitigation\":%.4f,"
                        + "\"MaxFallSpeedToEngageRoll\":%.4f}",
                numbers.jump(),
                numbers.landing(),
                numbers.rolledOff(),
                numbers.rolledLess());
    }
}
