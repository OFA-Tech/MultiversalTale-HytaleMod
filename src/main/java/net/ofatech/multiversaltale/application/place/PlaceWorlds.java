package net.ofatech.multiversaltale.application.place;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.ports.place.WorldOpener;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Opens each place's world when someone first needs it. One that cannot open never stops the others. */
public final class PlaceWorlds {

    private final Places places;
    private final WorldOpener opener;
    private final Log log;
    private static final Duration REMEMBERED = Duration.ofSeconds(10);

    private final Clock clock;
    private final Map<String, CompletableFuture<Boolean>> opening = new ConcurrentHashMap<>();
    private final Set<String> opened = ConcurrentHashMap.newKeySet();
    private final Map<String, String> unavailable = new ConcurrentHashMap<>();
    private final Map<String, Failure> failed = new ConcurrentHashMap<>();
    private final Map<String, Failure> noSafeSpot = new ConcurrentHashMap<>();

    private volatile Consumer<PlaceSheet> whenOpened = place -> {};

    public PlaceWorlds(Places places, WorldOpener opener, Log log, Clock clock) {
        this.places = places;
        this.opener = opener;
        this.log = log;
        this.clock = clock;
        places.checkFilesWith(this::missingFiles);
    }

    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    /** Warned once each, however often the sheets are read. A check that fails stops nothing. */
    private List<String> missingFiles(PlaceSheet place) {
        try {
            List<String> missing = opener.missingFiles(place);
            missing.stream().filter(warned::add).forEach(log::warn);
            return missing;
        } catch (RuntimeException | LinkageError e) {
            log.error("The files of " + place.id() + " could not be checked", e);
            return List.of();
        }
    }

    /** Run after a world has opened and before whoever asked for it goes on. */
    public void whenOpened(Consumer<PlaceSheet> then) {
        whenOpened = then;
    }

    /**
     * True once the world is ready, false if it could not open. Never fails. A failure is answered from memory for ten
     * seconds, or until the places are read again, because a portal block asks all the time.
     */
    public synchronized CompletableFuture<Boolean> open(PlaceSheet place) {
        CompletableFuture<Boolean> running = opening.get(place.id());
        if (running != null && !running.isDone()) {
            return running;
        }
        if (isRemembered(failed, place)) {
            return CompletableFuture.completedFuture(false);
        }
        // There before the opener runs, so that isOpening can answer without this lock.
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        opening.put(place.id(), result);
        int reloads = places.reloads();
        ask(place).whenComplete((done, error) -> {
            if (error == null) {
                unavailable.remove(place.id());
                opened.add(place.id());
                try {
                    whenOpened.accept(place);
                } catch (RuntimeException e) {
                    log.error("The world of " + place.id() + " opened, but could not be set up", e);
                }
                result.complete(true);
                return;
            }
            Throwable cause =
                    error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            opened.remove(place.id());
            unavailable.put(place.id(), cause.getMessage() == null ? cause.toString() : cause.getMessage());
            failed.put(place.id(), remember(reloads));
            log.error("The world of " + place.id() + " could not open", cause);
            result.complete(false);
        });
        return result;
    }

    public boolean isOpening(PlaceSheet place) {
        CompletableFuture<Boolean> running = opening.get(place.id());
        return running != null && !running.isDone();
    }

    /** Whether this world opened and is still there, so that a player can be taken there at once. */
    boolean isOpen(PlaceSheet place) {
        return opened.contains(place.id()) && opener.loaded(place);
    }

    /** Whether the arrival area of this place was just searched without finding a safe spot. */
    boolean hadNoSafeSpot(PlaceSheet place) {
        return isRemembered(noSafeSpot, place);
    }

    void foundNoSafeSpot(PlaceSheet place) {
        noSafeSpot.put(place.id(), remember(places.reloads()));
        log.warn("No safe spot to arrive at in " + place.id());
    }

    /** For ten seconds from now, unless the sheets were read again since that reload count. */
    private Failure remember(int reloads) {
        return new Failure(clock.now().plus(REMEMBERED), reloads);
    }

    private boolean isRemembered(Map<String, Failure> failures, PlaceSheet place) {
        Failure failure = failures.get(place.id());
        return failure != null && clock.now().isBefore(failure.until()) && failure.reloads() == places.reloads();
    }

    /** Why the last try to open this place failed. */
    public Optional<String> whyUnavailable(PlaceSheet place) {
        return Optional.ofNullable(unavailable.get(place.id()));
    }

    private CompletableFuture<Void> ask(PlaceSheet place) {
        try {
            places.claimWorld(place);
            return opener.open(place);
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    private record Failure(Instant until, int reloads) {}
}
