package net.ofatech.multiversaltale.domain.model.base;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.room.Cell;

/**
 * A launch base an admin placed.
 *
 * @param centre the middle of its pad, the layer on top of the ground
 * @param facing quarter turns from facing -z, as the admin stood
 * @param air whether it has an Air Maker
 * @param claim the id of its server claim, once there is one
 */
public record LaunchBase(
        String id, String world, Cell centre, int facing, boolean air, State state, Optional<String> claim) {

    public enum State {
        PLACING,
        STANDING,
        REMOVING
    }

    public String claimName() {
        return "Launch base " + id;
    }

    public LaunchBase with(State next, Optional<String> claimed) {
        return new LaunchBase(id, world, centre, facing, air, next, claimed);
    }
}
