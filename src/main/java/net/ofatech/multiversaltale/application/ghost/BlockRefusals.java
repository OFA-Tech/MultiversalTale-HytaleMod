package net.ofatech.multiversaltale.application.ghost;

import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Other mods' powers asking before they change a block for a player. */
public interface BlockRefusals {

    /**
     * @param may asked on the world's thread for each change a player makes through such a power
     * @return close it to stop
     */
    Subscription guard(Predicate<PlayerId> may);
}
