package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.space.EmergencyCall;

public interface CallDisplay {

    void received(PlayerId to, EmergencyCall call);

    /** Tells a player who passed out that their group was called. */
    void calledForYou(PlayerId caller);
}
