package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Consumer;

@FunctionalInterface
public interface Bodies {

    /** @param turn called for every player, dead ones too, on the thread of the world they are in */
    void everySecond(Consumer<LivingBody> turn);
}
