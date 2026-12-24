package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** What other mods say about how strong a danger is. A mod that fails gives no answer. */
@FunctionalInterface
public interface DangerSources {

    /** One answer from each mod that offers one. */
    List<Double> strengths(String danger, PlayerId player, Spot spot);
}
