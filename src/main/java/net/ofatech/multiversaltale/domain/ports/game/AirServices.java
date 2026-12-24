package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Tightness;

/** What other mods say about rooms. A mod that fails gives no answer. */
public interface AirServices {

    /** One answer from each mod that offers one. */
    List<Tightness> holdsAir(String block);

    /** Empty if no mod runs this machine; 0 if it does not run now. */
    Optional<Integer> airLimit(String world, Cell machine);
}
