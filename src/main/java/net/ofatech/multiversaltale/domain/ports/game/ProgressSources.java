package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** What other mods say has been reached. A mod that fails gives no answer. */
@FunctionalInterface
public interface ProgressSources {

    /** True if one says yes; empty if nobody answers. */
    Optional<Boolean> reached(String name, PlayerId player);
}
