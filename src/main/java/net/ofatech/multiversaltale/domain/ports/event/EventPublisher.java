package net.ofatech.multiversaltale.domain.ports.event;

import net.ofatech.multiversaltale.domain.event.DomainEvent;

public interface EventPublisher {

    /** Delivers {@code event} to every listener synchronously and returns it (to read cancellation). */
    <E extends DomainEvent> E publish(E event);

    /** For news nobody can change: where there is a thread of its own for news, no listener holds up the caller. */
    default void announce(DomainEvent event) {
        publish(event);
    }
}
