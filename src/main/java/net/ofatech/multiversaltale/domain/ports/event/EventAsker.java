package net.ofatech.multiversaltale.domain.ports.event;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.domain.event.DomainEvent;

public interface EventAsker {

    /**
     * Asks every listener of {@code type} whether something may happen, each with a new event and on a thread of its own.
     * One that throws or takes over a second says nothing.
     *
     * @return the first answer in the order of subscribing; done at once without listeners
     */
    <E extends DomainEvent> CompletableFuture<Optional<String>> ask(
            Class<E> type, Supplier<E> event, Function<E, Optional<String>> answer);
}
