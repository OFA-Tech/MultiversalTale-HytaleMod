package net.ofatech.multiversaltale.infrastructure.platforms.hytale.event;

import java.util.UUID;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;

/**
 * Tells of a leaving player once their connection really ends. Hytale may remove the same connection
 * twice, and the second time can come after the player is back.
 */
final class Departures<C> {

    private final Function<UUID, C> held;
    private final EventPublisher publisher;

    Departures(Function<UUID, C> held, EventPublisher publisher) {
        this.held = held;
        this.publisher = publisher;
    }

    void left(UUID uuid, C connection, PlayerInfo player) {
        if (held.apply(uuid) == connection) {
            publisher.publish(new PlayerLeft(player));
        }
    }
}
