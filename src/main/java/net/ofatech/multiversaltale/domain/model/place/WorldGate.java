package net.ofatech.multiversaltale.domain.model.place;

import java.util.Optional;
import java.util.function.Supplier;

/** Whether a world that Hytale is about to open stays closed. */
public final class WorldGate {

    private WorldGate() {}

    /**
     * @param ourName its name starts as those of our own places
     * @param ownerFile it has our file that says whose it is, damaged or not
     * @param listsUs its settings list this mod as required
     * @param disputed two or more places want its name and nothing says whose it is
     * @param check what else is wrong with a world of ours
     * @return why it stays closed; empty to leave it to Hytale
     */
    public static Optional<String> closed(
            boolean ourName, boolean ownerFile, boolean listsUs, boolean disputed, Supplier<Optional<String>> check) {
        // A dispute over a name only closes a world that is ours to close; the places are off either way.
        if (disputed && (ownerFile || listsUs)) {
            return Optional.of("two or more places want it and nothing says whose it is");
        }
        return ourName || (ownerFile && !disputed) ? check.get() : Optional.empty();
    }
}
