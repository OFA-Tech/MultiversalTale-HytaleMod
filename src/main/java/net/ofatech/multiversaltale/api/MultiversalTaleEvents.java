package net.ofatech.multiversaltale.api;

import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.Subscription;

/**
 * Events of this mod, for example {@code PlayerJoined} and {@code PlayerLeft}.
 * Listeners run synchronously on the thread that published the event.
 */
public interface MultiversalTaleEvents {

    /** Listens to {@code type} and its subtypes until the returned subscription is closed. */
    <E extends DomainEvent> Subscription subscribe(Class<E> type, Consumer<? super E> listener);
}
