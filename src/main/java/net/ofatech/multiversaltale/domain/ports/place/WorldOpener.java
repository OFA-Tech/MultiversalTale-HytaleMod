package net.ofatech.multiversaltale.domain.ports.place;

import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;

/** Loads a place's world, or makes it the first time. */
@FunctionalInterface
public interface WorldOpener {

    /** Fails with the reason, and then leaves the files of a world that already exists as they were. */
    CompletableFuture<Void> open(PlaceSheet place);

    /** False once a world that had opened was unloaded or removed. */
    default boolean loaded(PlaceSheet place) {
        return true;
    }
}
