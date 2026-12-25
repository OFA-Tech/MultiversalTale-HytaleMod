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

    Collection<PlayerId> players(String world);

    /** Every world that is open. */
    Collection<String> all();

    /** Runs the work on the world's own thread, if the world is open. */
    void weather(String world, Consumer<Weather> work);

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
