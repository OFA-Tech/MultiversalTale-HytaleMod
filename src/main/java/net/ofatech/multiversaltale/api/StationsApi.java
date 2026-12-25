package net.ofatech.multiversaltale.api;

import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.station.Station;

/** Players' space stations. Only open ones are listed. */
public interface StationsApi {

    /** The oldest first. */
    List<Station> list();

    /** The station whose land this spot is on. */
    Optional<Station> at(Spot spot);

    /** The stations this player owns or is a member of. */
    List<Station> of(PlayerId player);
}
