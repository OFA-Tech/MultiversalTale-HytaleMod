package net.ofatech.multiversaltale.api;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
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

    /**
     * The other universe this place, group or universe is in. Empty for a place of ours, for an unknown id, and while
     * the server setting "Other universes" is off.
     */
    Optional<String> universeOf(String placeId);

    /**
     * The place of {@code universeId} that repeats {@code placeId}, the first by id if there are several. To go there,
     * give its id to {@link #travel}. Empty if there is none or the server does not show it.
     */
    Optional<String> counterpart(String placeId, String universeId);

    /** The place this counterpart repeats; empty for every other place. */
    Optional<String> sourceOf(String placeId);

    /** Why this place's world could not be opened the last time it was tried. */
    Optional<String> whyUnavailable(String id);

    /** What was wrong with sheets and files at the last reading. */
    List<PlaceCatalog.Problem> problems();

    /**
     * Takes the player there with the same checks as the Places page, for a block or an item of yours. Call it on the
     * thread of the player's world. The player is told why a trip did not start.
     *
     * <p>{@code ASKED} means the player was told which of our dangers they are not protected from. A call takes them
     * anyway if it comes 1 to 30 seconds later and the player has been more than 3 blocks from where they were asked,
     * and either came back or calls from there. How often you call makes no difference, so standing in a portal is never
     * an answer. The player can also answer with {@code /places go}.
     *
     * <p>Another mod can refuse the trip by cancelling {@code PlaceEntering}, which every way to a place asks first.
     */
    CompletableFuture<TripEnd> travel(PlayerId player, String placeId);

    /** Takes the player back to where they left the ordinary world. Free, without a permission. */
    CompletableFuture<TripEnd> goBack(PlayerId player);

    /** Reads all files again, if this player may do that. */
    Result<Void> reload(PlayerId player);
}
