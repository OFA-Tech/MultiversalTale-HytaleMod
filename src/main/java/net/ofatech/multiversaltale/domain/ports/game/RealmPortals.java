package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import java.util.function.BiConsumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** A pack's block or item that uses our {@code MT_EnterRealm} and {@code MT_LeaveRealm} interactions. */
public interface RealmPortals {

    /** Called with the player, the realm id and the block used (empty when Hytale names no block). */
    @FunctionalInterface
    interface RealmEnter {
        void enter(PlayerId player, String realm, Optional<Spot> spot);
    }

    /** A pack's block or item used {@code MT_EnterRealm {"Realm": id}}. */
    void onEnterRealm(RealmEnter entered);

    /** A pack's block or item used {@code MT_LeaveRealm}. */
    void onLeaveRealm(BiConsumer<PlayerId, Optional<Spot>> left);
}
