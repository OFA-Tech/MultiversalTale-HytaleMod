package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.ofatech.multiversaltale.domain.ports.place.WorldJumps;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * Each place gets rules of its own, Hytale's with other movement numbers, so that Hytale itself gives them to a player
 * on every join, respawn and game mode change, and counts landing damage with them.
 */
public final class HytaleJumps implements WorldJumps {

    private static final String PREFIX = "MT_Jumps_";

    /** A movement file of Hytale's: its name, its jump speed and the three landing speeds. */
    record Numbers(String id, double jump, double landing, double rolledOff, double rolledLess) {}

    interface Game {
        /** What Hytale's own world rules use. */
        Numbers normal();

        /** @return false if Hytale refused either file */
        boolean load(String id, String movementParent, String movementJson, String rulesJson);

        /** @param changed the numbers behind {@code id} are new, so players who are there need them too */
        void use(String world, String id, boolean changed);
    }

    private final Game game;
    private final Log log;
    private final Set<String> refused = new HashSet<>();
    private final Map<String, Numbers> loaded = new HashMap<>();

    public HytaleJumps(Log log) {
        this(new HytaleJumpRules(log), log);
    }

    HytaleJumps(Game game, Log log) {
        this.game = game;
        this.log = log;
    }

    @Override
    public synchronized void set(String world, double speedScale) {
        String id = PREFIX + world;
        Numbers normal = game.normal();
        Numbers wanted = new Numbers(
                normal.id(),
                normal.jump() * speedScale,
                normal.landing() * speedScale,
                normal.rolledOff() * speedScale,
                normal.rolledLess() * speedScale);
        boolean changed = !wanted.equals(loaded.get(world));
        if (changed && !load(id, wanted)) {
            if (refused.add(world)) {
                log.warn("Hytale refused the jump rules of " + world + ", so it keeps its own");
            }
            return;
        }
        loaded.put(world, wanted);
        refused.remove(world);
        game.use(world, id, changed);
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
