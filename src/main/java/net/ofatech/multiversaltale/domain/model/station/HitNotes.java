package net.ofatech.multiversaltale.domain.model.station;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Hits;

/**
 * What has to outlive a restart about the hits of a station that stays still.
 *
 * @param spot where the station was when these were worked out
 * @param announced the hits known a day ahead, which close it
 * @param passed the body that crossed it unannounced while its owner was away; empty once they were told
 */
public record HitNotes(Vec spot, List<Hits.Hit> announced, String passed) {

    public HitNotes {
        announced = List.copyOf(announced);
    }
}
