package net.ofatech.multiversaltale.api;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Realms that are hidden layers or have their own worlds. Can be called from any thread. */
public interface RealmsApi {

    /** The id of the player's hidden layer, or the own-land realm they stand in, if any. */
    Optional<String> of(PlayerId player);

    /**
     * Enters a hidden layer in the current world or starts a trip to a realm with its own world.
     * Your mod decides who may enter: neither travel permission nor the sheet's player entry rule is required.
     * For own land, {@link Entered#OK} means travel was started; it can still fail before arrival.
     * {@link Entered#REFUSED} includes travel rules that stop a trip from starting.
     */
    Entered enter(PlayerId player, String realm);

    /** Leaves the current layer or starts a return trip from own land. False if neither could be done. */
    boolean leave(PlayerId player);

    /**
     * Lets the player watch a hidden layer of the world they are in, from outside: they see who is in it and can do nothing
     * else. No right is asked: your mod decides who may, and takes it back with {@link #unwatch}. It ends when they
     * leave the world or the server, enter a realm, or the realm or our mod stops. Own-land realms return
     * {@link Entered#OTHER_WORLD}.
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
        /** A listener said no or a trip could not start. */
        REFUSED,
        /** Watching is from outside: they are in a realm. */
        INSIDE,
        /** They are watching, and stop first. */
        WATCHING
    }
}
