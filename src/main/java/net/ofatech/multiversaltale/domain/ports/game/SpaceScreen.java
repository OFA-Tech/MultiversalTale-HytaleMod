package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import java.util.function.Consumer;

/** One player's open Space page: their meters, suit and drift, one line each, in their language. */
public interface SpaceScreen {

    List<String> view();

    /** @param listener told when the lines change */
    void onChange(Consumer<List<String>> listener);

    void closed();
}
