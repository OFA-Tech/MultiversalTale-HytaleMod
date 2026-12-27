package net.ofatech.multiversaltale.api;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.station.LinkChoice;
import net.ofatech.multiversaltale.domain.model.station.LinkPreview;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.result.Result;

/** Players' space stations. Only open ones are listed. */
public interface StationsApi {
    enum Gravity {
        OFF,
        UNPOWERED,
        UNAVAILABLE,
        RUNNING
    }

    /** Loaded generators belonging to an open station, by block position. */
    Map<Spot, Gravity> gravityGenerators(String station);

    /** Whether a running generator covers a known closed room at these feet. Does not start a search. */
    boolean hasGeneratorWeight(Spot feet);

    /** Sets the loaded block as the station owner or a recorded trusted member. */
    CompletableFuture<Result<Void>> switchGravity(PlayerId actor, Spot block, boolean on);

    /** The oldest first. */
    List<Station> list();

    /** The station whose land this spot is on. */
    Optional<Station> at(Spot spot);

    /** The stations this player owns or is a member of. */
    List<Station> of(PlayerId player);

    /**
     * The bodies an open station can follow, nearest first. The actor must be its owner or an admin, here and in the
     * calls below. Following nothing, the empty string, is always a choice and is not listed.
     * No star is ever listed: following one fails with {@code Station.Star}.
     */
    Result<List<LinkChoice>> linkChoices(PlayerId actor, String station);

    /** What the station would have if it followed this body; completes off the calling thread. */
    CompletableFuture<Result<LinkPreview>> previewLink(PlayerId actor, String station, String body);

    /** Changes what the station follows. Not during a hit, nor in the day before an announced one. */
    Result<Station> follow(PlayerId actor, String station, String body);
}
