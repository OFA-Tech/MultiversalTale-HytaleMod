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

    enum Entered {
        OK,
        /** Realms cannot be entered yet in this version. */
        NOT_OPEN,
        UNKNOWN,
        /** The realm's sheet lets no player in by themselves. */
        CLOSED,
        NOT_ONLINE,
        OTHER_WORLD,
        ALREADY,
        /** A listener of {@code RealmEntering} said no. */
        REFUSED
    }
}
