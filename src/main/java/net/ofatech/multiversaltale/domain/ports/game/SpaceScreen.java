package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.space.SpaceView;

/** One player's open Space page: their meters, suit and drift, and their ways out while they are stranded. */
public interface SpaceScreen {

    SpaceView view();

    /** @param listener told when the page changes */
    void onChange(Consumer<SpaceView> listener);

    void act(String action);

    /** The give up slider is at its end, or was moved off it. */
    void hold(boolean on);

    void release();

    void closed();
}
