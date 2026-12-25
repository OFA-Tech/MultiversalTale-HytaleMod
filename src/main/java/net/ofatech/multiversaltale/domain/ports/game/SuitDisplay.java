package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus;

public interface SuitDisplay {

    /** Why a push did nothing. */
    enum Refusal {
        NO_SUIT,
        NOT_FLOATING,
        NO_GAS,
        NO_THRUSTERS
    }

    /** Stays until it is replaced or hidden. */
    void show(PlayerId player, SuitStatus status);

    void refuse(PlayerId player, Refusal why);

    void hide(PlayerId player);
}
