package net.ofatech.multiversaltale.application.ghost;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.game.Claims;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Death;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Ghost;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Who is a ghost, and how far and how long. Kept over a restart. */
public final class Ghosts {

    public record Rules(boolean on, int range, int minutes) {}

    private static final String KEY = "ghost";
    private static final String WORLD = "w:";

    /** Kept per player: the realm a death was sent to, remembered at death and not asked again at respawn. */
    private static final String DEATH_REALM = "mt-death-realm";

    /** @param good where the ghost was last allowed to be */
    private record State(Spot died, Spot good, int seconds) {}

    private final Supplier<Rules> rules;
    private final Claims claims;
    private final PlayerKeep keep;
    private final Consumer<PlayerId> left;
    private final Predicate<UUID> playersCreature;
    private final Predicate<PlayerId> refused;
    private final Function<Death, Optional<String>> realmOfDeath;
    private final Log log;
    private final Map<PlayerId, Optional<State>> states = new ConcurrentHashMap<>();

    public Ghosts(
            Supplier<Rules> rules,
            Claims claims,
            PlayerKeep keep,
            Consumer<PlayerId> left,
            Predicate<UUID> playersCreature,
            Predicate<PlayerId> refused,
            Function<Death, Optional<String>> realmOfDeath,
            Log log) {
        this.log = log;
        this.refused = refused;
        this.left = left;
        this.playersCreature = playersCreature;
        this.rules = rules;
        this.claims = claims;
        this.keep = keep;
        this.realmOfDeath = realmOfDeath;
    }

    /**
     * A world that handles its own death mode skips {@link #mayBecome} but still chooses a realm.
     */
    public void noteDeathRealm(Death death) {
        rememberRealmIfMatch(death);
    }

    /**
     * Remembers the realm choice first. The ghost itself is only saved once the game has accepted ghost mode.
     */
    public boolean mayBecome(Death death) {
        // The realm takes this death first: never a ghost.
        if (rememberRealmIfMatch(death).isPresent()) {
            return false;
        }
        if (!rules.get().on() || death.byPlayer() || !claims.mayUseWithoutTrust(death.player(), death.at())) {
            return false;
        }
        return (death.creature() == null || !playersCreature.test(death.creature())) && !refused.test(death.player());
    }

    /**
     * Chooses the realm that takes {@code death}, remembers it at death and clears it when nothing matches.
     * Independent of ghosts: the ghost rules below only run for deaths no realm matched.
     */
    private Optional<String> rememberRealmIfMatch(Death death) {
        Optional<String> realm = realmOfDeath.apply(death);
        keep.write(
                death.player(),
                DEATH_REALM,
                realm.map(id -> Map.of("r:" + id, 1.0)).orElseGet(Map::of));
        return realm;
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
        if (distance(at, state.died()) <= now.range() && claims.mayUse(player, at)) {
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

    /** The realm a death was sent to, remembered at death and not asked again at respawn; empty if none. */
    public Optional<String> deathRealm(PlayerId player) {
        Map<String, Double> numbers = keep.read(player, DEATH_REALM);
        return numbers.keySet().stream()
                .filter(name -> name.startsWith("r:"))
                .map(name -> name.substring(2))
                .findFirst();
    }

    /** Forget the remembered death realm once the trip has been handled. */
    public void clearDeathRealm(PlayerId player) {
        keep.write(player, DEATH_REALM, Map.of());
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
