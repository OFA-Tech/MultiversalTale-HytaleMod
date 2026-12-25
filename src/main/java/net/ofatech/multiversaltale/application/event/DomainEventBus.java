package net.ofatech.multiversaltale.application.event;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.api.MultiversalTaleEvents;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * In-process event bus shared by our features and other mods. A listener runs on the publishing thread, except where
 * that thread must not be held up: then the events are told in order by one thread of their own.
 */
public final class DomainEventBus implements MultiversalTaleEvents, EventPublisher, EventAsker {

    private final Log log;
    private final Map<Class<?>, List<Consumer<Object>>> listeners = new ConcurrentHashMap<>();

    /** Events that wait for a slow listener; the ones after that are lost. */
    private static final int WAITING = 1000;

    private static final Duration STOP = Duration.ofSeconds(2);

    private static final Duration ANSWER = Duration.ofSeconds(1);

    private final Set<Consumer<Object>> complained = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean full = new AtomicBoolean();
    private final Map<Consumer<Object>, ClassLoader> owners = new ConcurrentHashMap<>();
    private final Set<Optional<ClassLoader>> failedAtOnce = ConcurrentHashMap.newKeySet();
    private volatile BooleanSupplier holdsUp = () -> false;
    private volatile boolean newsThread;
    private ThreadPoolExecutor news;
    private boolean closed;

    public DomainEventBus(Log log) {
        this.log = log;
    }

    @Override
    public <E extends DomainEvent> Subscription subscribe(Class<E> type, Consumer<? super E> listener) {
        Consumer<Object> delivery = event -> listener.accept(type.cast(event));
        List<Consumer<Object>> forType = listeners.computeIfAbsent(type, key -> new CopyOnWriteArrayList<>());
        ClassLoader mod = listener.getClass().getClassLoader();
        if (mod != null) {
            owners.put(delivery, mod);
        }
        forType.add(delivery);
        return () -> {
            forType.remove(delivery);
            owners.remove(delivery);
        };
    }

    /** Says on which threads nobody else's code may run. */
    public void handOffWhen(BooleanSupplier threadMustNotWait) {
        holdsUp = threadMustNotWait;
        newsThread = true;
    }

    @Override
    public <E extends DomainEvent> E publish(E event) {
        if (holdsUp.getAsBoolean()) {
            later(event);
        } else {
            tell(event);
        }
        return event;
    }

    @Override
    public void announce(DomainEvent event) {
        if (newsThread) {
            later(event);
        } else {
            tell(event);
        }
    }

    @Override
    public <E extends DomainEvent> CompletableFuture<Optional<String>> ask(
            Class<E> type, Supplier<E> event, Function<E, Optional<String>> answer) {
        List<CompletableFuture<Optional<String>>> asked = listeners.entrySet().stream()
                .filter(forType -> forType.getKey().isAssignableFrom(type))
                .flatMap(forType -> forType.getValue().stream())
                .map(listener -> ask(listener, event.get(), answer))
                .toList();
        return CompletableFuture.allOf(asked.toArray(CompletableFuture[]::new))
                .thenApply(done -> asked.stream()
                        .map(CompletableFuture::join)
                        .flatMap(Optional::stream)
                        .findFirst());
    }

    @Override
    public <E extends DomainEvent> boolean cancelledNow(Class<E> type, Supplier<E> event, Predicate<E> cancelled) {
        boolean refused = false;
        for (var forType : listeners.entrySet()) {
            if (!forType.getKey().isAssignableFrom(type)) {
                continue;
            }
            for (Consumer<Object> listener : forType.getValue()) {
                E asked = event.get();
                try {
                    listener.accept(asked);
                    refused |= cancelled.test(asked);
                } catch (Throwable e) {
                    // Each mod has a class loader of its own.
                    ClassLoader mod = owners.get(listener);
                    if (failedAtOnce.add(Optional.ofNullable(mod))) {
                        log.error(
                                "A listener of " + type.getSimpleName()
                                        + " threw, so it was not heeded; this is said once for its mod",
                                e);
                    }
                }
            }
        }
        return refused;
    }

    // shortcut: a listener that hangs for good keeps one parked virtual thread per question; stop asking it after a few
    // if a server ever shows that.
    private <E extends DomainEvent> CompletableFuture<Optional<String>> ask(
            Consumer<Object> listener, E event, Function<E, Optional<String>> answer) {
        return CompletableFuture.supplyAsync(
                        () -> {
                            listener.accept(event);
                            return answer.apply(event);
                        },
                        work -> Thread.ofVirtual()
                                .name("MultiversalTale question")
                                .start(work))
                .orTimeout(ANSWER.toMillis(), TimeUnit.MILLISECONDS)
                .exceptionally(error -> {
                    if (complained.add(listener)) {
                        log.error(
                                "A listener of " + event.getClass().getSimpleName()
                                        + " threw or took over a second, so it was not heeded; this is said once",
                                error);
                    }
                    return Optional.empty();
                });
    }

    private synchronized void later(DomainEvent event) {
        // A turn may still be running after clear(): it must not leave a thread behind.
        if (closed) {
            return;
        }
        if (news == null) {
            news = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(WAITING), work -> {
                Thread thread = new Thread(work, "MultiversalTale news");
                thread.setDaemon(true);
                return thread;
            });
        }
        try {
            news.execute(() -> tell(event));
            if (news.getQueue().size() < WAITING / 2) {
                full.set(false);
            }
        } catch (RejectedExecutionException e) {
            if (!full.getAndSet(true)) {
                log.warn("A listener is so slow that " + WAITING + " events wait for it; new ones are lost until it"
                        + " catches up");
            }
        }
    }

    private void tell(DomainEvent event) {
        listeners.forEach((type, forType) -> {
            if (type.isInstance(event)) {
                for (Consumer<Object> listener : forType) {
                    deliver(listener, event);
                }
            }
        });
    }

    /** Waits a moment for what is still to be told, never for a listener that hangs. */
    public void clear() {
        ThreadPoolExecutor last;
        synchronized (this) {
            closed = true;
            last = news;
            news = null;
        }
        // Waited for without the lock: a turn that publishes now must not wait with us.
        if (last != null) {
            last.shutdown();
            try {
                if (!last.awaitTermination(STOP.toMillis(), TimeUnit.MILLISECONDS)) {
                    last.shutdownNow();
                    log.warn("A listener has not come back, so the events still waiting are lost");
                }
            } catch (InterruptedException e) {
                last.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        listeners.clear();
        owners.clear();
    }

    private void deliver(Consumer<Object> listener, DomainEvent event) {
        try {
            listener.accept(event);
        } catch (Throwable e) {
            log.error("A listener of " + event.getClass().getSimpleName() + " failed", e);
        }
    }
}
