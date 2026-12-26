package net.ofatech.multiversaltale.api;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Who is in which realm, a layer of a world. Can be called from any thread. */
public interface RealmsApi {

    /** The id of the realm the player is in; empty in the normal layer. */
    Optional<String> of(PlayerId player);

    /**
     * Puts the player in a realm of the world they are in. No right is asked and the sheet need not let players enter:
     * your mod decides who may.
     */
    Entered enter(PlayerId player, String realm);

    /** False if they were in no realm. */
    boolean leave(PlayerId player);

    /**
     * Lets the player watch a realm of the world they are in, from outside: they see who is in it and can do nothing
     * else. No right is asked: your mod decides who may, and takes it back with {@link #unwatch}. It ends when they
     * leave the world or the server, enter a realm, or the realm or our mod stops.
     */
    Entered watch(PlayerId player, String realm);

    /** False if they were watching no realm. */
    boolean unwatch(PlayerId player);

    /** The id of the realm the player watches; empty for one who watches none. */
    Optional<String> watching(PlayerId player);

    enum Entered {
        OK,
        UNKNOWN,
        /** The realm's sheet lets no player in by themselves. */
        CLOSED,
        NOT_ONLINE,
        OTHER_WORLD,
        ALREADY,
        /** A listener of {@code RealmEntering} said no. */
        REFUSED,
        /** Watching is from outside: they are in a realm. */
        INSIDE,
        /** They are watching, and stop first. */
        WATCHING
    }
}
