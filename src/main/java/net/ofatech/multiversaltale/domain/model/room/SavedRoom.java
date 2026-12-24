package net.ofatech.multiversaltale.domain.model.room;

import java.time.Instant;
import java.util.Optional;

/**
 * What a machine keeps when it is not loaded. The room itself is searched again.
 *
 * @param air whether its room held air
 * @param airEnds when that air runs out, if it does
 */
public record SavedRoom(boolean on, boolean air, Optional<Instant> airEnds) {

    public static final SavedRoom NEW = new SavedRoom(true, false, Optional.empty());
}
