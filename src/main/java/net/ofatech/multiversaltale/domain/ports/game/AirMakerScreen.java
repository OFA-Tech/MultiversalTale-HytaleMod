package net.ofatech.multiversaltale.domain.ports.game;

import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.room.AirMakerView;

/** One player's open page of an Air Maker. Every right is checked again on every call. */
public interface AirMakerScreen {

    AirMakerView view();

    void switchTo(boolean on);

    /** Marks the way to the hole for this player. */
    void showWay();

    /** @param listener told when the page shows something else without a click */
    void onChange(Consumer<AirMakerView> listener);

    void closed();
}
