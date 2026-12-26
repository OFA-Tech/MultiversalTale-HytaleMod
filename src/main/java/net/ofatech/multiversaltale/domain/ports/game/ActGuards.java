package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/**
 * Another mod's "may this player act?" check: a player our rule holds loses claims of others that trust them, typed
 * commands, its travel and its private messages.
 */
@FunctionalInterface
public interface ActGuards {

    /**
     * The subscription must be closed with the mod. {@code held} is asked on any thread and must answer at once.
     *
     * @param reason language key of the line a held player reads
     * @param wayOut the command, with its subcommands, a held player may still type
     */
    Subscription guard(Predicate<PlayerId> held, String reason, String wayOut);
}
