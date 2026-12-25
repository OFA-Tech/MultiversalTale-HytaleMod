package net.ofatech.multiversaltale.api;

import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.Subscription;

/**
 * Events of this mod, for example {@code PlayerJoined} and {@code PlayerLeft}.
 * Listeners run on the thread where the event happens; what our timers tell is told in order by a thread of its own.
 */
public interface MultiversalTaleEvents {

    /** Listens to {@code type} and its subtypes until the returned subscription is closed. */
    <E extends DomainEvent> Subscription subscribe(Class<E> type, Consumer<? super E> listener);
}
