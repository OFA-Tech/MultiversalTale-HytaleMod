package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Collection;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.room.Cell;

/** The land claims that protect launch bases: everybody may use what is there, only admins build. */
public interface LaunchBaseClaims {

    /** Claims the land under these blocks for the server. Empty if it could not, and then nothing is left claimed. */
    Optional<String> create(String name, String world, Collection<Cell> cells);

    /** The server claim of this name, for one that a crash left without its base knowing. */
    Optional<String> find(String name, String world);

    /** True once the land is not claimed. */
    boolean release(String claimId);
}
