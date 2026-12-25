package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.station.Station;

/** The land claims that protect stations. */
public interface StationClaims {

    /** Whether claims can be made and changed right now. */
    boolean working();

    /** Claims the land around a block for the server. Empty if it could not, and then nothing is left claimed. */
    Optional<String> create(String name, String world, int blockX, int blockZ);

    /** The server claim of this name at this block, for one that a crash left without its station knowing. */
    Optional<String> find(String name, String world, int blockX, int blockZ);

    /**
     * Makes the claim of the station match it: its name, the owner and members building, or only using once it is
     * closed, and nobody else. False if it could not.
     */
    boolean keep(Station station);

    /** True once the land is not claimed. */
    boolean release(String claimId);
}
