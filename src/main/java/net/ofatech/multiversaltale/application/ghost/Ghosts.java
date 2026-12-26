package net.ofatech.multiversaltale.application.ghost;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Death;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Ghost;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Who is a ghost, and how far and how long. Kept over a restart. */
public final class Ghosts {

    public record Rules(boolean on, int range, int minutes) {}

    private static final String KEY = "ghost";
    private static final String WORLD = "w:";

    /** @param good where the ghost was last allowed to be */
    private record State(Spot died, Spot good, int seconds) {}

    private final Supplier<Rules> rules;
    private final BiPredicate<PlayerId, Spot> mayUse;
    private final PlayerKeep keep;
    private final Consumer<PlayerId> left;
    private final Predicate<UUID> playersCreature;
    private final Predicate<PlayerId> refused;
    private final Log log;
    private final Map<PlayerId, Optional<State>> states = new ConcurrentHashMap<>();

    public Ghosts(
            Supplier<Rules> rules,
            BiPredicate<PlayerId, Spot> mayUse,
            PlayerKeep keep,
            Consumer<PlayerId> left,
            Predicate<UUID> playersCreature,
            Predicate<PlayerId> refused,
            Log log) {
        this.log = log;
        this.refused = refused;
        this.left = left;
        this.playersCreature = playersCreature;
        this.rules = rules;
        this.mayUse = mayUse;
        this.keep = keep;
    }

    /** Saves nothing: the game may still refuse the mode. */
    public boolean mayBecome(Death death) {
        if (!rules.get().on() || death.byPlayer() || !mayUse.test(death.player(), death.at())) {
            return false;
        }
        return (death.creature() == null || !playersCreature.test(death.creature())) && !refused.test(death.player());
    }

    /** The game has the player in ghost mode now. */
    public synchronized void became(Death death) {
        put(death.player(), new State(death.at(), death.at(), 0));
    }

    public void turn(Ghost ghost) {
        PlayerId player = ghost.player();
        State state = state(player).orElse(null);
        if (state == null) {
            ghost.revive(() -> {});
            return;
        }
        Rules now = rules.get();
        int seconds = state.seconds() + 1;
        Spot at = ghost.at();
        boolean over = now.minutes() > 0 && seconds >= now.minutes() * 60;
        if (!now.on() || over || !at.world().equals(state.died().world())) {
            // Ended only once they are out: who leaves first is still a ghost at their next join.
            ghost.revive(() -> end(player));
            return;
        }
        Spot good = state.good();
        if (distance(at, state.died()) <= now.range() && mayUse.test(player, at)) {
            good = at;
        } else {
            ghost.moveTo(good);
        }
        synchronized (this) {
            // Ended while the claims were asked: it stays ended.
            if (states.get(player).orElse(null) == state) {
                put(player, new State(state.died(), good, seconds));
            }
        }
    }

    /** The ghost is over. True only for the one call that ended it. */
    public boolean end(PlayerId player) {
        boolean was;
        synchronized (this) {
            was = isGhost(player);
            states.put(player, Optional.empty());
            // This runs between leaving the mode and Hytale's respawn: nothing may stop that.
            try {
                keep.write(player, KEY, Map.of());
            } catch (RuntimeException e) {
                log.error("The end of a ghost could not be saved; they may be a ghost again at their next join", e);
            }
        }
        // Outside the lock: a listener may wait for a thread that wants it.
        if (was) {
            left.accept(player);
        }
        return was;
    }

    public boolean isGhost(PlayerId player) {
        return state(player).isPresent();
    }

    private Optional<State> state(PlayerId player) {
        return states.computeIfAbsent(player, this::read);
    }

    private void put(PlayerId player, State state) {
        states.put(player, Optional.of(state));
        Map<String, Double> numbers = new HashMap<>();
        numbers.put("x", state.died().x());
        numbers.put("y", state.died().y());
        numbers.put("z", state.died().z());
        numbers.put("seconds", (double) state.seconds());
        numbers.put(WORLD + state.died().world(), 1.0);
        keep.write(player, KEY, numbers);
    }

    private Optional<State> read(PlayerId player) {
        Map<String, Double> numbers = keep.read(player, KEY);
        return numbers.keySet().stream()
                .filter(name -> name.startsWith(WORLD))
                .findFirst()
                .map(name -> {
                    Spot died = new Spot(
                            name.substring(WORLD.length()),
                            numbers.getOrDefault("x", 0.0),
                            numbers.getOrDefault("y", 0.0),
                            numbers.getOrDefault("z", 0.0));
                    return new State(
                            died, died, numbers.getOrDefault("seconds", 0.0).intValue());
                });
    }

    private static double distance(Spot one, Spot other) {
        return new Vec(one.x() - other.x(), one.y() - other.y(), one.z() - other.z()).length();
    }
}
