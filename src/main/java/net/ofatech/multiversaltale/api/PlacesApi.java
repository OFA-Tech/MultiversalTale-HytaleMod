package net.ofatech.multiversaltale.api;

import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.result.Result;

/** The places of this server. */
public interface PlacesApi {

    /**
     * Adds a place from the JSON text of a place sheet. Call it in your setup, before Hytale opens saved worlds. Its
     * terrain and weather come from your asset pack. An admin's file for it is {@code places/<mod>.<name>.json}.
     *
     * <p>A world stays with the mod and id it was made for. If another mod gives the same id or the same world name, that
     * one is off, see {@link #problems()}. While no world exists yet, the higher priority wins, then the mod that comes
     * first in the alphabet.
     *
     * @return close it to take the place out again; players there are sent back and the world's files stay
     * @throws IllegalArgumentException with the wrong field and the reason, or for an id that is ours
     */
    Subscription register(String modId, int priority, String sheet);

    List<PlaceSheet> list();

    Optional<PlaceSheet> get(String id);

    /** Why this place's world could not be opened the last time it was tried. */
    Optional<String> whyUnavailable(String id);

    /** What was wrong with sheets and files at the last reading. */
    List<PlaceCatalog.Problem> problems();

    /** Reads all files again, if this player may do that. */
    Result<Void> reload(PlayerId player);
}
