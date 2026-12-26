package net.ofatech.multiversaltale.domain.model.place;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * A layer of a world: the same ground, without the same interactions. A player is in one realm of a world or in none.
 *
 * @param name translation key
 * @param world id of the world it is a layer of
 * @param channels a channel that is left out has its {@link Crossing#NONE} default
 * @param playersMayEnter whether a player may enter by command or the Places page; admins and mods always can
 * @param useBlocks whether someone in the realm may use, break and place the world's blocks, which are shared
 * @param watchers who may watch it from outside; admins always may
 */
public record Realm(
        String id,
        String name,
        String world,
        Map<Channel, Crossing> channels,
        boolean playersMayEnter,
        boolean useBlocks,
        boolean stayOnDeath,
        Set<PlayerId> watchers) {

    /** What the server can keep apart. */
    public enum Channel {
        SEEING("seeing"),
        CHAT("chat"),
        VOICE("voice"),
        HITTING("hitting");

        private final String field;

        Channel(String field) {
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /** {@code IN}: someone outside can see, hear or hit what is inside, never the other way. */
    public enum Crossing {
        BOTH,
        IN,
        OUT,
        NONE
    }

    public Realm {
        channels = Map.copyOf(channels);
        watchers = Set.copyOf(watchers);
    }

    /** A realm only admins and other mods watch. */
    public Realm(
            String id,
            String name,
            String world,
            Map<Channel, Crossing> channels,
            boolean playersMayEnter,
            boolean useBlocks,
            boolean stayOnDeath) {
        this(id, name, world, channels, playersMayEnter, useBlocks, stayOnDeath, Set.of());
    }

    public Crossing crossing(Channel channel) {
        return channels.getOrDefault(channel, Crossing.NONE);
    }

    /**
     * Whether {@code actor} may see, hear or hit {@code target}.
     *
     * @param actor the realm of the one who sees, hears or hits; empty for the normal layer
     */
    public static boolean reaches(Channel channel, Optional<Realm> actor, Optional<Realm> target) {
        if (actor.map(Realm::id).equals(target.map(Realm::id))) {
            return true;
        }
        // Between two realms both must let it pass: out of the target's and into the actor's.
        return target.map(inside -> inside.crossing(channel))
                        .map(crossing -> crossing == Crossing.BOTH || crossing == Crossing.IN)
                        .orElse(true)
                && actor.map(inside -> inside.crossing(channel))
                        .map(crossing -> crossing == Crossing.BOTH || crossing == Crossing.OUT)
                        .orElse(true);
    }
}
