package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;

/** One player's open Places page. Every right is checked again on every call. */
public interface PlacesScreen {

    /** Whether the control to give up, which runs to 100, counts as held at this value. */
    static boolean heldAtEnd(Float value) {
        return value != null && value >= 95;
    }

    PlacesView view();

    /** @param action from a {@link PlacesView.Button}, or "choose:" and the id of a place */
    void act(String action);

    /** @param on whether the control to give up is held down; may be repeated while it is */
    void hold(boolean on);

    /** The control was let go. Gives up if it was held long enough. */
    void release();

    /** @param listener told when the page shows something else without a click */
    void onChange(Consumer<PlacesView> listener);

    void closed();
}
