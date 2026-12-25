package net.ofatech.multiversaltale.infrastructure.platforms.hytale.event;

import java.util.UUID;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;

/**
 * Tells of a leaving player. Hytale may remove the same connection twice, so a leave can be told twice;
 * it is not told when the player is already back on another connection.
 */
final class Departures<C> {

    private final Function<UUID, C> held;
    private final EventPublisher publisher;

    Departures(Function<UUID, C> held, EventPublisher publisher) {
        this.held = held;
        this.publisher = publisher;
    }

    void left(UUID uuid, C connection, PlayerInfo player) {
        C current = held.apply(uuid);
        if (current == null || current == connection) {
            publisher.publish(new PlayerLeft(player));
        }
    }
}
