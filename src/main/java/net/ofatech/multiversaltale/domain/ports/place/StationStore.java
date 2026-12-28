package net.ofatech.multiversaltale.domain.ports.place;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.IntPredicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.Station;

/** The saved stations. A record that cannot be read is left out of the list and kept in the file. */
public interface StationStore {

    /** Whether the file could be read. While it could not, nothing is saved and no station may be made or changed. */
    boolean readable();

    List<Station> all();

    /** What {@link #takeSpot} answers when no spot of the grid fits. */
    int FULL = -1;

    /**
     * The first spot that fits among those nobody had before, also not a station that is gone, saved once. {@link #FULL}
     * if none is left, which saves nothing; empty if it could not be saved.
     */
    OptionalInt takeSpot(IntPredicate fits);

    /**
     * Another spot after a taken one, chosen like {@link #takeSpot} but written only by the {@link #save} that follows,
     * so a purchase saves its spot once however many it tries. {@link #FULL} if none is left.
     */
    int skipSpot(IntPredicate fits);

    /** Adds the station or replaces the one with its id. False if it could not be saved. */
    boolean save(Station station);

    /** Saves them all in one write: all or none. */
    boolean saveAll(List<Station> changed);

    boolean remove(String id);

    default Optional<HitNotes> hitNotes(String station) {
        return Optional.empty();
    }

    default void note(String station, HitNotes notes) {}

    /** Keeps a player's name, so that a member who is offline can still be picked. */
    default void remember(PlayerId player, String name) {}

    default Optional<String> name(PlayerId player) {
        return Optional.empty();
    }
}
