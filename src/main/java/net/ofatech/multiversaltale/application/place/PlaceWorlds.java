package net.ofatech.multiversaltale.application.place;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.ports.place.WorldOpener;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Opens each place's world when someone first needs it. One that cannot open never stops the others. */
public final class PlaceWorlds {

    private final Places places;
    private final WorldOpener opener;
    private final Log log;
    private final Map<String, CompletableFuture<Boolean>> opening = new HashMap<>();
    private final Map<String, String> unavailable = new ConcurrentHashMap<>();

    public PlaceWorlds(Places places, WorldOpener opener, Log log) {
        this.places = places;
        this.opener = opener;
        this.log = log;
    }

    /** True once the world is ready, false if it could not open. Never fails, and asking again tries again. */
    public synchronized CompletableFuture<Boolean> open(PlaceSheet place) {
        CompletableFuture<Boolean> running = opening.get(place.id());
        if (running != null && !running.isDone()) {
            return running;
        }
        CompletableFuture<Boolean> opened = ask(place).handle((done, error) -> {
            if (error == null) {
                unavailable.remove(place.id());
                return true;
            }
            Throwable cause =
                    error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            unavailable.put(place.id(), cause.getMessage() == null ? cause.toString() : cause.getMessage());
            log.error("The world of " + place.id() + " could not open", cause);
            return false;
        });
        opening.put(place.id(), opened);
        return opened;
    }

    public synchronized boolean isOpening(PlaceSheet place) {
        CompletableFuture<Boolean> running = opening.get(place.id());
        return running != null && !running.isDone();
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
}
