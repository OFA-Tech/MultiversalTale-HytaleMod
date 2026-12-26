package net.ofatech.multiversaltale.domain.ports.place;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.Station;

/** The saved stations. A record that cannot be read is left out of the list and kept in the file. */
public interface StationStore {

    /** Whether the file could be read. While it could not, nothing is saved and no station may be made or changed. */
    boolean readable();

    List<Station> all();

    /** A spot nobody had before, also not a station that is gone; empty if that could not be saved. */
    OptionalInt takeSpot();

    /** Adds the station or replaces the one with its id. False if it could not be saved. */
    boolean save(Station station);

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
