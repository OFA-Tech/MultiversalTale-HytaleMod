package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;

/** What the page in the hub can do. Every right is checked again on every call. */
public interface Menu {

    /** Who else is online, by name. */
    List<PlayerInfo> others(PlayerId player);

    void openPlaces(PlayerId player);

    void openSpace(PlayerId player);

    /**
     * Gives air to another player, or pulls them.
     *
     * @param other null when nobody was picked
     * @return the answer in the player's language
     */
    String help(PlayerId player, PlayerId other, boolean pull);

    String stopHelping(PlayerId player);

    /** A ghost comes back to life. */
    String comeBack(PlayerId player);
}
