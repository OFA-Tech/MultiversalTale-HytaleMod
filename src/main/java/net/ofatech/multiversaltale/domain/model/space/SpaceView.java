package net.ofatech.multiversaltale.domain.model.space;

import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;

/**
 * The Space page of one player.
 *
 * @param ways only while they are stranded
 * @param letGo the give up slider goes back to its start
 * @param note the answer to the last press, or empty
 */
public record SpaceView(List<String> lines, Optional<Ways> ways, boolean letGo, String note) {

    /**
     * @param group only for somebody in a group
     * @param goBack only for somebody with a free way back
     */
    public record Ways(Optional<PlacesView.Button> group, PlacesView.Button near, Optional<PlacesView.Button> goBack) {}
}
