package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Collection;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** What the sky needs from the game's worlds. */
public interface SkyWorlds {

    /** The name of the main world, which stands for the Earth. */
    Optional<String> main();

    /** Chances in the sky follow from it. */
    long seed();

    /** A number that changes when a world is loaded anew, with the weather of its configuration again. */
    long opening(String world);

    Collection<PlayerId> players(String world);

    /** Every world that is open. */
    Collection<String> all();

    /** Runs the work on the world's own thread, if the world is open. */
    boolean weather(String world, Consumer<Weather> work);

    /** Runs the work on the world's own thread after what it is doing now, if the world is open. */
    void run(String world, Runnable work);

    /** The one weather a whole world can be held to. */
    interface Weather {

        /** The one it is held to now. */
        Optional<String> forced();

        /** The one its saved configuration holds it to, which we never write. */
        Optional<String> configured();

        boolean exists(String id);

        /** Until the next start of the world at the longest. Empty lets the game choose again. */
        void force(Optional<String> id);
    }
}
