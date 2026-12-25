package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.ToDoubleFunction;
import net.ofatech.multiversaltale.domain.event.Subscription;

/** How strong the sun is in each world, for a mod that wants to know. */
@FunctionalInterface
public interface SunOffers {

    /**
     * @param strength by world name, Earth being 1; answers at once on any thread
     * @return closing takes it back
     */
    Subscription start(ToDoubleFunction<String> strength);
}
